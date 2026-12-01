package com.cryptoswap.compliance.infrastructure.client.didit;

import com.cryptoswap.compliance.application.config.DiditProperties;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.github.f4b6a3.uuid.UuidCreator;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// Maps Didit's vocabulary onto clear, flagged or unavailable; what a result means is the Compliance policy's.
// An answer that breaks Didit's contract is unavailable, so the policy fails closed on it. A 4xx caused by our
// own configuration is not a result at all: it throws, so nothing is recorded (ADR-0019).
// The calls are not retried here. A wallet screening is a POST without an idempotency key, and a creation retried
// by exchange-service screens again after an unavailable result. A transaction is created under a new id on every
// call, because Didit answers 400 to an id it has seen, and that is never a result.
@Slf4j
@Component
class DiditScreeningAdapter implements ScreeningProvider {

  private static final String SCREENED = "SCREENED";
  private static final String TRANSACTION_SCREENING = "TRANSACTION_SCREENING";
  private static final String COMPLETED = "COMPLETED";
  private static final String APPROVED = "APPROVED";
  private static final String DECLINED = "DECLINED";
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int BANNED = 418;
  private static final List<String> SEVERITY_NAMES = List.of("UNKNOWN", "LOW", "MEDIUM", "HIGH", "CRITICAL");
  private static final Set<String> SEVERITIES = Set.copyOf(SEVERITY_NAMES);

  private final DiditFeignClient didit;
  private final Set<String> flaggedSeverities;

  DiditScreeningAdapter(DiditFeignClient didit, DiditProperties properties) {
    this.didit = didit;
    this.flaggedSeverities = flaggedSeveritiesOf(properties);
  }

  // A severity Didit does not list, or none at all, would let every severity through as clear, so the service
  // refuses to start instead.
  private static Set<String> flaggedSeveritiesOf(DiditProperties properties) {
    var configured = Set.copyOf(properties.flaggedSeverities());
    if (configured.isEmpty() || !SEVERITIES.containsAll(configured)) {
      throw new IllegalArgumentException(
        "application.clients.didit.flagged-severities must name one or more of %s, not %s".formatted(
          SEVERITY_NAMES, configured));
    }
    return configured;
  }

  @Override
  public ScreeningResult screenAddress(Asset asset, String address) {
    return call("wallet screening", asset,
      () -> resultOf(didit.screenWallet(new DiditWalletScreeningRequest(address, blockchainOf(asset)))));
  }

  @Override
  public ScreeningResult screenDeposit(UUID exchangeId, DepositTransaction transaction) {
    var request = transactionRequestOf(exchangeId, transaction);
    return call("transaction screening", transaction.asset(),
      () -> resultOf(didit.createTransaction(request)));
  }

  private static ScreeningResult call(String screening, Asset asset, Supplier<ScreeningResult> call) {
    try {
      return call.get();
    } catch (FeignException e) {
      if (refusedOurRequest(e.status())) {
        // Status and body only: the request, and so its x-api-key header, is never logged.
        log.error("Didit refused the {} for {} with {}: {}", screening, asset, e.status(), e.contentUTF8());
        throw ScreeningProviderClientException.refused(e.status(), e);
      }
      log.error("Didit {} failed for {}: {}", screening, asset, e.status(), e);
      return ScreeningResult.UNAVAILABLE;
    }
  }

  private static DiditTransactionRequest transactionRequestOf(UUID exchangeId, DepositTransaction transaction) {
    var asset = transaction.asset();
    return new DiditTransactionRequest(
      UuidCreator.getTimeBased().toString(),
      "finance",
      true,
      new DiditTransactionRequest.Details("INBOUND", transaction.amount().value().toPlainString(), asset.coin(),
        "crypto", "deposit", transaction.transactionHash(),
        new DiditTransactionRequest.CryptoParams(blockchainOf(asset))),
      new DiditTransactionRequest.Subject("individual", exchangeId.toString(), DiditTransactionRequest.GUEST,
        new DiditTransactionRequest.PaymentMethod("crypto_wallet", transaction.depositAddress())));
  }

  // ADR-0019: a 4xx answers a request built from our configuration, except a rate limit (429) or a ban (418),
  // which make Didit unavailable.
  private static boolean refusedOurRequest(int status) {
    return status >= 400 && status < 500 && status != TOO_MANY_REQUESTS && status != BANNED;
  }

  // Didit screens USDT and USDC (ERC-20) on Ethereum.
  private static String blockchainOf(Asset asset) {
    return switch (asset) {
      case BTC -> "BTC";
      case ETH, USDT, USDC -> "ETH";
    };
  }

  private ScreeningResult resultOf(@Nullable DiditWalletScreeningResponse response) {
    if (response == null || !SCREENED.equals(response.status())) {
      log.warn("Didit did not screen the address: status {}", response == null ? null : response.status());
      return ScreeningResult.UNAVAILABLE;
    }
    var sanctionsHit = response.sanctionsHit();
    var severity = response.severity();
    if (sanctionsHit == null || severity == null || !SEVERITIES.contains(severity)) {
      log.warn("Didit answered SCREENED without a usable verdict: sanctions_hit {}, severity {}", sanctionsHit,
        severity);
      return ScreeningResult.UNAVAILABLE;
    }
    if (sanctionsHit || flaggedSeverities.contains(severity)) {
      return ScreeningResult.FLAGGED;
    }
    return ScreeningResult.CLEAR;
  }

  // A flag Didit has given counts first: a completed screening with a flagged severity, or a declined transaction,
  // is flagged whatever else is pending. Otherwise only completed screenings with severities Didit lists, under a
  // transaction status, are a verdict: clear when the transaction is APPROVED, flagged when Didit holds it (in
  // review, waiting on the user). Anything else, a pending screening included, is unavailable.
  private ScreeningResult resultOf(@Nullable DiditTransactionResponse response) {
    if (response == null) {
      log.warn("Didit answered the transaction screening with no body");
      return ScreeningResult.UNAVAILABLE;
    }
    var providerResults = response.providerResults();
    var screenings = providerResults == null
      ? List.<DiditTransactionResponse.ProviderResult>of()
      : providerResults.stream()
        .filter(result -> result != null && TRANSACTION_SCREENING.equals(result.resultType()))
        .toList();
    if (DECLINED.equals(response.status()) || screenings.stream().anyMatch(this::flags)) {
      return ScreeningResult.FLAGGED;
    }
    if (response.status() == null || screenings.isEmpty()
      || !screenings.stream().allMatch(DiditScreeningAdapter::isVerdict)) {
      log.warn("Didit did not complete the transaction screening: transaction {}, screenings {}", response.status(),
        screenings);
      return ScreeningResult.UNAVAILABLE;
    }
    return APPROVED.equals(response.status()) ? ScreeningResult.CLEAR : ScreeningResult.FLAGGED;
  }

  private boolean flags(DiditTransactionResponse.ProviderResult screening) {
    return isVerdict(screening) && flaggedSeverities.contains(screening.severity());
  }

  // Set.copyOf refuses to look up null, so a missing severity is tested first.
  private static boolean isVerdict(DiditTransactionResponse.ProviderResult screening) {
    var severity = screening.severity();
    return COMPLETED.equals(screening.status()) && severity != null && SEVERITIES.contains(severity);
  }
}

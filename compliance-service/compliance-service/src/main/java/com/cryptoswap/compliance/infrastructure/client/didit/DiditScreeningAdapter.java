package com.cryptoswap.compliance.infrastructure.client.didit;

import com.cryptoswap.compliance.application.config.DiditProperties;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// Maps Didit's vocabulary onto clear, flagged or unavailable; what a result means is the Compliance policy's.
// An answer that breaks Didit's contract is unavailable, so the policy fails closed on it. A 4xx caused by our
// own configuration is not a result at all: it throws, so nothing is recorded (ADR-0019).
// The call is not retried here: it is a POST, and Didit's API takes no idempotency key. A creation
// retried by exchange-service screens again after an unavailable result.
@Slf4j
@Component
class DiditScreeningAdapter implements ScreeningProvider {

  private static final String SCREENED = "SCREENED";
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
    try {
      return resultOf(didit.screenWallet(new DiditWalletScreeningRequest(address, blockchainOf(asset))));
    } catch (FeignException e) {
      if (refusedOurRequest(e.status())) {
        // Status and body only: the request, and so its x-api-key header, is never logged.
        log.error("Didit refused the wallet screening for {} with {}: {}", asset, e.status(), e.contentUTF8());
        throw ScreeningProviderClientException.refused(e.status(), e);
      }
      log.error("Didit wallet screening failed for {}: {}", asset, e.status(), e);
      return ScreeningResult.UNAVAILABLE;
    }
  }

  // ADR-0019: a 4xx answers a request built from our configuration, except a rate limit (429) or a ban (418),
  // which make Didit unavailable.
  private static boolean refusedOurRequest(int status) {
    return status >= 400 && status < 500 && status != TOO_MANY_REQUESTS && status != BANNED;
  }

  // Didit screens USDT and USDC (ERC-20) as addresses on Ethereum.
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
}

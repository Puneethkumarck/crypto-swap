package com.cryptoswap.compliance.infrastructure.client.didit;

import com.cryptoswap.compliance.application.config.DiditProperties;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// Maps Didit's vocabulary onto clear, flagged or unavailable; what a result means is the Compliance policy's.
// An answer that breaks Didit's contract is unavailable, so the policy fails closed on it.
// The call is not retried here: it is a POST, and Didit's API takes no idempotency key. A creation
// retried by exchange-service screens again after an unavailable result.
@Slf4j
@Component
class DiditScreeningAdapter implements ScreeningProvider {

  private static final String SCREENED = "SCREENED";
  private static final Set<String> SEVERITIES = Set.of("UNKNOWN", "LOW", "MEDIUM", "HIGH", "CRITICAL");

  private final DiditFeignClient didit;
  private final Set<String> flaggedSeverities;

  DiditScreeningAdapter(DiditFeignClient didit, DiditProperties properties) {
    this.didit = didit;
    this.flaggedSeverities = Set.copyOf(properties.flaggedSeverities());
  }

  @Override
  public ScreeningResult screenAddress(Asset asset, String address) {
    try {
      return resultOf(didit.screenWallet(new DiditWalletScreeningRequest(address, blockchainOf(asset))));
    } catch (FeignException e) {
      if (e.status() >= 400 && e.status() < 500) {
        log.info("Didit refused the wallet screening for {}: {}", asset, e.status(), e);
      } else {
        log.error("Didit wallet screening failed for {}: {}", asset, e.status(), e);
      }
      return ScreeningResult.UNAVAILABLE;
    }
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

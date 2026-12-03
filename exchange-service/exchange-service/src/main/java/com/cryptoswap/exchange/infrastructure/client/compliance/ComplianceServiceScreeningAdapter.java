package com.cryptoswap.exchange.infrastructure.client.compliance;

import static com.cryptoswap.exchange.infrastructure.client.compliance.ComplianceServiceFailures.SERVICE;

import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.client.ComplianceServiceClient;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.RecipientScreening;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

// compliance-service's Recipient Address screening at creation. compliance-service answers its own
// vendor's outage with its policy's decision, so only compliance-service itself can be unavailable
// here: no answer, a 5xx, or an answer that cannot be used (not JSON, or without its decision or
// Exchange) is tried up to three times, then a 503 the Guest may retry. A 4xx or a decision about
// another Exchange is our fault, a sanitised 500 (ADR-0019, #80, #115). Repeating is safe: compliance-
// service answers a repeated screening of an Exchange ID, Asset and address with the decision on record.
@Component
@RequiredArgsConstructor
class ComplianceServiceScreeningAdapter implements RecipientScreening {

  private final ComplianceServiceClient complianceServiceClient;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public ScreeningDecision screen(UUID exchangeId, Asset asset, String recipientAddress) {
    ScreeningDecisionResponse answer;
    try {
      answer = complianceServiceClient.screenRecipientAddress(new RecipientAddressScreeningRequest(exchangeId,
        assetOf(asset), recipientAddress));
    } catch (ComplianceServiceException e) {
      throw ComplianceServiceFailures.translate(e);
    }
    if (answer == null || answer.exchangeId() == null) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "no answer, or one without its Exchange", null);
    }
    if (!exchangeId.equals(answer.exchangeId())) {
      throw DependencyRefusedException.unusableAnswer(SERVICE, "a decision about another Exchange", null);
    }
    if (answer.decision() == null) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "an answer without a decision", null);
    }
    return switch (answer.decision()) {
      case PROCEED -> ScreeningDecision.PROCEED;
      case HOLD -> ScreeningDecision.HOLD;
      case REFUSE -> ScreeningDecision.REFUSE;
    };
  }

  static com.cryptoswap.compliance.api.model.Asset assetOf(Asset asset) {
    return switch (asset) {
      case BTC -> com.cryptoswap.compliance.api.model.Asset.BTC;
      case ETH -> com.cryptoswap.compliance.api.model.Asset.ETH;
      case USDT -> com.cryptoswap.compliance.api.model.Asset.USDT;
      case USDC -> com.cryptoswap.compliance.api.model.Asset.USDC;
    };
  }
}

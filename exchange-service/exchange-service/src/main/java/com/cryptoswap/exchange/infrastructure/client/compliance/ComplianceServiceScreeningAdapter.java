package com.cryptoswap.exchange.infrastructure.client.compliance;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.client.ComplianceServiceClient;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.RecipientScreening;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.infrastructure.client.BrokenOffAnswers;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// compliance-service's Recipient Address screening at creation. compliance-service answers its own
// vendor's outage with its policy's decision, so only compliance-service itself can be unavailable
// here: no answer (a body that broke off after the headers included) or 5xx is a 503 the Guest may
// retry; a 4xx or an answer about another Exchange is our fault, a sanitised 500 (ADR-0019, #80).
@Component
@RequiredArgsConstructor
class ComplianceServiceScreeningAdapter implements RecipientScreening {

  static final String SERVICE = "compliance-service";
  private static final int SERVER_ERROR = 500;

  private final ComplianceServiceClient complianceServiceClient;

  @Override
  public ScreeningDecision screen(UUID exchangeId, Asset asset, String recipientAddress) {
    com.cryptoswap.compliance.api.model.ScreeningDecisionResponse answer;
    try {
      answer = complianceServiceClient.screenRecipientAddress(new RecipientAddressScreeningRequest(exchangeId,
        assetOf(asset), recipientAddress));
    } catch (ComplianceServiceException e) {
      if (BrokenOffAnswers.brokenOff(e)) {
        throw DependencyUnavailableException.of(SERVICE, 0, e);
      }
      var status = e.httpStatus();
      if (status <= 0 || status >= SERVER_ERROR) {
        throw DependencyUnavailableException.of(SERVICE, status, e);
      }
      throw DependencyRefusedException.refused(SERVICE, status, e.error().map(ApiError::code).orElse(null), e);
    }
    if (!exchangeId.equals(answer.exchangeId()) || answer.decision() == null) {
      throw DependencyRefusedException.unusableAnswer(SERVICE, "a decision about another Exchange, or none", null);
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

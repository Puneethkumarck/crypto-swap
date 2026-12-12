package com.cryptoswap.exchange.infrastructure.client.compliance;

import static com.cryptoswap.exchange.infrastructure.client.compliance.ComplianceServiceFailures.SERVICE;

import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.client.ComplianceServiceClient;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.AddressScreening;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ComplianceServiceScreeningAdapter implements AddressScreening {

  private final ComplianceServiceClient complianceServiceClient;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public ScreeningDecision screen(String reference, UUID exchangeId, Asset asset, String address) {
    var answer = ask(new RecipientAddressScreeningRequest(exchangeId, assetOf(asset), address, reference));
    if (answer.exchangeId() == null) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "no answer, or one without its Exchange", null);
    }
    if (!exchangeId.equals(answer.exchangeId())) {
      throw DependencyRefusedException.unusableAnswer(SERVICE, "a decision about another Exchange", null);
    }
    return decisionOf(answer);
  }

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public ScreeningDecision screenForUnassignedDeposit(String reference, UUID unassignedDepositId, Asset asset,
    String address) {
    var answer = ask(RecipientAddressScreeningRequest.forUnassignedDeposit(unassignedDepositId, assetOf(asset),
      address, reference));
    if (answer.unassignedDepositId() == null) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "an answer without its unassigned deposit", null);
    }
    if (!unassignedDepositId.equals(answer.unassignedDepositId()) || answer.exchangeId() != null) {
      throw DependencyRefusedException.unusableAnswer(SERVICE, "a decision about another subject", null);
    }
    return decisionOf(answer);
  }

  private ScreeningDecisionResponse ask(RecipientAddressScreeningRequest request) {
    ScreeningDecisionResponse answer;
    try {
      answer = complianceServiceClient.screenRecipientAddress(request);
    } catch (ComplianceServiceException e) {
      throw ComplianceServiceFailures.translate(e);
    }
    if (answer == null) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "no answer, or one without its Exchange", null);
    }
    return answer;
  }

  private static ScreeningDecision decisionOf(ScreeningDecisionResponse answer) {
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

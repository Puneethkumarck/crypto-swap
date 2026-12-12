package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.RefundRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningStart;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RefundScreeningActivitiesImpl implements RefundScreeningActivities {

  private final RefundRequester refundRequester;
  private final ExchangeCommandHandler commandHandler;

  @Override
  public RefundScreeningStart requestRefundScreening(UUID exchangeId, RefundReason reason) {
    return commandHandler.requestRefundScreening(exchangeId, reason);
  }

  @Override
  public RefundScreeningStart requestVenueReturnScreening(UUID exchangeId) {
    return commandHandler.requestVenueReturnScreening(exchangeId);
  }

  @Override
  public RefundScreeningEnd applyRefundScreening(UUID exchangeId, String reference, ScreeningDecision decision) {
    return refundRequester.applyRefundScreening(exchangeId, reference, decision);
  }

  @Override
  public void refundScreeningTimedOut(UUID exchangeId, String reference) {
    commandHandler.refundScreeningTimedOut(exchangeId, reference);
  }
}

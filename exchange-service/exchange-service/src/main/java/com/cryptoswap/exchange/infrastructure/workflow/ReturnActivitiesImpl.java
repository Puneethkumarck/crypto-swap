package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackSettlement;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.PayoutSignalMapper;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.VenueOrderSignalMapper;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ReturnActivitiesImpl implements ReturnActivities {

  private final ExchangeCommandHandler commandHandler;
  private final PayoutSignalMapper mapper;
  private final VenueOrderSignalMapper venueOrderMapper;

  @Override
  public @Nullable ResultWait requestSellBack(UUID exchangeId) {
    return commandHandler.requestSellBack(exchangeId).orElse(null);
  }

  @Override
  public ConversionStep applySellBack(UUID exchangeId, VenueOrderSignal result) {
    return commandHandler.applySellBack(exchangeId, venueOrderMapper.toResult(result));
  }

  @Override
  public void sellBackTimedOut(UUID exchangeId) {
    commandHandler.sellBackTimedOut(exchangeId);
  }

  @Override
  public ResultWait requestSellBackPosting(UUID exchangeId) {
    return commandHandler.requestSellBackPosting(exchangeId);
  }

  @Override
  public SellBackPostingEnd applySellBackPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    return commandHandler.applySellBackPosting(exchangeId, reference, outcome);
  }

  @Override
  public void sellBackPostingTimedOut(UUID exchangeId) {
    commandHandler.sellBackPostingTimedOut(exchangeId);
  }

  @Override
  public SellBackSettlement settleSellBack(UUID exchangeId) {
    return commandHandler.settleSellBack(exchangeId);
  }

  @Override
  public void applyShortfall(UUID exchangeId, String origin, boolean posted) {
    commandHandler.applyShortfall(exchangeId, origin, posted);
  }

  @Override
  public void applySurplusPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    commandHandler.applySurplusPosting(exchangeId, reference, outcome);
  }

  @Override
  public void surplusPostingTimedOut(UUID exchangeId) {
    commandHandler.surplusPostingTimedOut(exchangeId);
  }

  @Override
  public @Nullable ResultWait requestVenueReturn(UUID exchangeId) {
    return commandHandler.requestVenueReturn(exchangeId).orElse(null);
  }

  @Override
  public PayoutOutcome applyVenueReturn(UUID exchangeId, PayoutSignal result) {
    return commandHandler.applyVenueReturn(exchangeId, mapper.toResult(result));
  }

  @Override
  public void venueReturnTimedOut(UUID exchangeId) {
    commandHandler.venueReturnTimedOut(exchangeId);
  }

  @Override
  public ResultWait requestVenueReturnPosting(UUID exchangeId) {
    return commandHandler.requestVenueReturnPosting(exchangeId);
  }

  @Override
  public void applyVenueReturnPosting(UUID exchangeId, PostingOutcome outcome) {
    commandHandler.applyVenueReturnPosting(exchangeId, outcome);
  }

  @Override
  public void venueReturnPostingTimedOut(UUID exchangeId) {
    commandHandler.venueReturnPostingTimedOut(exchangeId);
  }
}

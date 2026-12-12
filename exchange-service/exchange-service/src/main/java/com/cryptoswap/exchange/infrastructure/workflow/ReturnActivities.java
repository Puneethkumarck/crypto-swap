package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackSettlement;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@ActivityInterface
public interface ReturnActivities {

  @ActivityMethod
  @Nullable
  ResultWait requestSellBack(UUID exchangeId);

  @ActivityMethod
  ConversionStep applySellBack(UUID exchangeId, VenueOrderSignal result);

  @ActivityMethod
  void sellBackTimedOut(UUID exchangeId);

  @ActivityMethod
  ResultWait requestSellBackPosting(UUID exchangeId);

  @ActivityMethod
  SellBackPostingEnd applySellBackPosting(UUID exchangeId, String reference, PostingOutcome outcome);

  @ActivityMethod
  void sellBackPostingTimedOut(UUID exchangeId);

  @ActivityMethod
  SellBackSettlement settleSellBack(UUID exchangeId);

  @ActivityMethod
  void applyShortfall(UUID exchangeId, String origin, boolean posted);

  @ActivityMethod
  void applySurplusPosting(UUID exchangeId, String reference, PostingOutcome outcome);

  @ActivityMethod
  void surplusPostingTimedOut(UUID exchangeId);

  @ActivityMethod
  @Nullable
  ResultWait requestVenueReturn(UUID exchangeId);

  @ActivityMethod
  PayoutOutcome applyVenueReturn(UUID exchangeId, PayoutSignal result);

  @ActivityMethod
  void venueReturnTimedOut(UUID exchangeId);

  @ActivityMethod
  ResultWait requestVenueReturnPosting(UUID exchangeId);

  @ActivityMethod
  void applyVenueReturnPosting(UUID exchangeId, PostingOutcome outcome);

  @ActivityMethod
  void venueReturnPostingTimedOut(UUID exchangeId);
}

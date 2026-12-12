package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import java.util.UUID;

public interface ExchangeWorkflowSignals {

  void depositSeen(UUID exchangeId, SeenDeposit deposit);

  void depositDropped(UUID exchangeId, String transferId);

  void depositPosted(UUID exchangeId, String reference, PostingOutcome outcome);

  void depositScreened(UUID exchangeId, String reference, ScreeningDecision decision);

  void addressScreened(UUID exchangeId, String reference, ScreeningDecision decision);

  void transferSettled(UUID exchangeId, String reference, TransferResult result);

  void venueCredited(UUID exchangeId, String reference);

  void venueOrderSettled(UUID exchangeId, String reference, VenueOrderResult result);

  void payoutSettled(UUID exchangeId, String reference, PayoutResult result);

  void refundAddressGiven(UUID exchangeId);

  void approvalAnswered(UUID exchangeId);

  void reviewDecided(UUID exchangeId);

  void recoveryOrdered(UUID exchangeId);

  void shortfallSettled(UUID exchangeId, String origin, boolean posted);
}

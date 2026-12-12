package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositStateUpdater;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.PostingRetryOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.ReturnOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@NoArgsConstructor(access = PRIVATE)
public final class UnassignedDepositFixtures {

  public static final String UNASSIGNED_ADDRESS = "bc1qunassigned0deposit0address0for0tests0q8x7k2";
  public static final String RETURN_ADDRESS = "bc1qsender0return0address0for0tests0z7y6x5w4v3";
  public static final String SOME_RETURN_KEY = "5b0e7c1a-8d3f-4e2b-9c6a-1f0d2e3c4b5a";
  public static final String OTHER_RETURN_KEY = "6c1f8d2b-9e4a-4f3c-8d7b-2a1e3f4d5c6b";
  public static final String RETURN_HASH = "4b7d9f1a3c5e7b9d1f3a5c7e9b1d3f5a7c9e1b3d5f7a9c1e3b5d7f9a1c3e5b7d";
  public static final CryptoAmount DEPOSIT_AMOUNT = new CryptoAmount(new BigDecimal("0.01"), Asset.BTC);
  public static final CryptoAmount FEE_ESTIMATE = new CryptoAmount(new BigDecimal("0.00005"), Asset.BTC);
  public static final CryptoAmount FEE_PAID = new CryptoAmount(new BigDecimal("0.00004"), Asset.BTC);
  public static final String FAILURE_REASON = "The custody vendor refused the send";

  public static final String SOME_RETRY_KEY = "retry-1-ledger-fixed";
  public static final String OTHER_RETRY_KEY = "retry-2-ledger-fixed";
  public static final String RETRY_REASON = "Ledger fixed";

  public static final PostingRetryOrder SOME_POSTING_RETRY_ORDER = new PostingRetryOrder(SOME_RETRY_KEY,
    RETRY_REASON, ALICE_USER);

  public static final PostingRetryOrder OTHER_POSTING_RETRY_ORDER = new PostingRetryOrder(OTHER_RETRY_KEY,
    RETRY_REASON, ALICE_USER);

  public static final ReturnOrder SOME_RETURN_ORDER = new ReturnOrder(SOME_RETURN_KEY, RETURN_ADDRESS, SOME_REASON,
    ALICE_USER);

  public static final ReturnOrder SOME_RETURN_ORDER_AGAIN = new ReturnOrder(OTHER_RETURN_KEY, RETURN_ADDRESS,
    SOME_REASON, ALICE_USER);

  public static SeenDeposit unassignedSeenDeposit(int confirmations) {
    return new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, DEPOSIT_AMOUNT, confirmations);
  }

  public static SeenDeposit unassignedSeenDeposit(String transferId, CryptoAmount amount, int confirmations) {
    return new SeenDeposit(transferId, SOME_TRANSACTION_HASH, amount, confirmations);
  }

  public static UnassignedDeposit confirmingDeposit() {
    return UnassignedDeposit.createNew(UNASSIGNED_ADDRESS, unassignedSeenDeposit(1), 2, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit();
  }

  public static UnassignedDeposit confirmingDeposit(CryptoAmount amount, int requiredConfirmations) {
    return UnassignedDeposit.createNew(UNASSIGNED_ADDRESS, unassignedSeenDeposit(SOME_TRANSFER_ID, amount, 0),
      requiredConfirmations, SOME_DEPOSIT_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit droppedDeposit() {
    return confirmingDeposit().dropped(SOME_DROP_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit depositPostingTriggered() {
    return depositPostingTriggered(confirmingDeposit());
  }

  public static UnassignedDeposit depositPostingTriggered(UnassignedDeposit confirming) {
    var steps = confirming.depositSteps(unassignedSeenDeposit(confirming.transferId(), confirming.amount(),
      confirming.requiredConfirmations()), SOME_DEPOSIT_CLOCK);
    return new UnassignedDepositStateUpdater().apply(confirming, steps).getLast().unassignedDeposit();
  }

  public static UnassignedDeposit depositPostingCompleted() {
    return depositPostingTriggered().depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit depositPostingCompleted(CryptoAmount amount) {
    return depositPostingTriggered(confirmingDeposit(amount, 1)).depositPosted(PostingOutcome.POSTED,
      SOME_DEPOSIT_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit depositPostingCompleted(String transferId, String depositAddress,
    CryptoAmount amount) {
    var confirming = UnassignedDeposit.createNew(depositAddress, unassignedSeenDeposit(transferId, amount, 0), 1,
      SOME_DEPOSIT_CLOCK).unassignedDeposit();
    return depositPostingTriggered(confirming).depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit();
  }

  public static UnassignedDeposit depositPostingTriggered(String transferId) {
    return depositPostingTriggered(UnassignedDeposit.createNew(UNASSIGNED_ADDRESS,
      unassignedSeenDeposit(transferId, DEPOSIT_AMOUNT, 0), 1, SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  public static UnassignedDeposit returnTriggered(String transferId) {
    return depositPostingCompleted(transferId, UNASSIGNED_ADDRESS, DEPOSIT_AMOUNT).returnRequested(
      SOME_RETURN_ORDER, FEE_ESTIMATE, SOME_ACTION_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit returnTriggered() {
    return depositPostingCompleted().returnRequested(SOME_RETURN_ORDER, FEE_ESTIMATE, SOME_ACTION_CLOCK)
      .unassignedDeposit();
  }

  public static UnassignedDeposit returnFailed() {
    return returnTriggered().returnFailed(null, FAILURE_REASON, null, SOME_DEPOSIT_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit returnCompleted() {
    return returnTriggered().returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit dropPostingTriggered() {
    return dropPostingTriggered(depositPostingCompleted());
  }

  public static UnassignedDeposit dropPostingTriggered(UnassignedDeposit posted) {
    return new UnassignedDepositStateUpdater().apply(posted, posted.dropSteps(SOME_DROP_CLOCK)).getLast()
      .unassignedDeposit();
  }

  public static UnassignedDeposit droppedWhilePostingTriggered() {
    var triggered = depositPostingTriggered();
    return new UnassignedDepositStateUpdater().apply(triggered, triggered.dropSteps(SOME_DROP_CLOCK)).getLast()
      .unassignedDeposit();
  }

  public static UnassignedDeposit returnFeePostingTriggered() {
    return returnFeePostingTriggered(returnTriggered());
  }

  public static UnassignedDeposit returnFeePostingTriggered(UnassignedDeposit triggered) {
    return new UnassignedDepositStateUpdater().apply(triggered, triggered.returnFailedSteps(RETURN_HASH,
      FAILURE_REASON, FEE_PAID, SOME_DEPOSIT_CLOCK)).getLast().unassignedDeposit();
  }

  public static UnassignedDeposit returnFeePostingFailed() {
    return returnFeePostingTriggered().returnFeePosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit();
  }

  public static UnassignedDeposit feePostingRetried() {
    return returnFeePostingFailed().postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit returnPostingTriggered() {
    return returnCompleted().returnPostingTriggered(SOME_DEPOSIT_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit depositPostingFailed() {
    return depositPostingTriggered().depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit depositPostingRetried() {
    return depositPostingFailed().postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit dropPostingFailed() {
    return dropPostingTriggered().dropPosted(PostingOutcome.REFUSED, SOME_DROP_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit dropPostingRetried() {
    return dropPostingFailed().postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit returnPostingFailed() {
    return returnPostingTriggered().returnPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit returnPostingRetried() {
    return returnPostingFailed().postingRetried(SOME_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK).unassignedDeposit();
  }

  public static UnassignedDeposit bothPostingsRetried() {
    return depositPostingRetried().depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit()
      .returnRequested(SOME_RETURN_ORDER, FEE_ESTIMATE, SOME_ACTION_CLOCK).unassignedDeposit()
      .returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit()
      .returnPostingTriggered(SOME_DEPOSIT_CLOCK).unassignedDeposit()
      .returnPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK).unassignedDeposit()
      .postingRetried(OTHER_POSTING_RETRY_ORDER, SOME_ACTION_CLOCK).unassignedDeposit();
  }
}

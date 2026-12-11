package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.Limits;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveDelay;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class HoldingFixtures {

  public static final String SOME_HELD_ADDRESS_KEY = "held-1-ownership-checked";
  public static final String OTHER_HELD_ADDRESS_KEY = "held-2-not-the-guest";
  public static final String SOME_HELD_ADDRESS_REASON = "Ownership checked";
  public static final HeldRefundAddressOrder SOME_HELD_ADDRESS_RELEASE = new HeldRefundAddressOrder(
    SOME_HELD_ADDRESS_KEY, HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS, SOME_HELD_ADDRESS_REASON);
  public static final HeldRefundAddressOrder SOME_HELD_ADDRESS_REFUSAL = new HeldRefundAddressOrder(
    OTHER_HELD_ADDRESS_KEY, HeldRefundAddressOutcome.REFUSE, SOME_REFUND_ADDRESS, "Not the Guest's deposit");

  public static final HoldingMoveDelay SOME_HOLDING_MOVE_DELAY = new HoldingMoveDelay(Duration.ofDays(7));
  public static final Instant SOME_HOLDING_MOVE_TIME = SOME_REFUND_TIME.plus(Duration.ofDays(7));
  public static final Clock SOME_HOLDING_MOVE_CLOCK = Clock.fixed(SOME_HOLDING_MOVE_TIME, ZoneOffset.UTC);
  public static final Instant SOME_HOLDING_REFUND_TIME = SOME_HOLDING_MOVE_TIME.plus(Duration.ofDays(30));
  public static final Clock SOME_HOLDING_REFUND_CLOCK = Clock.fixed(SOME_HOLDING_REFUND_TIME, ZoneOffset.UTC);

  public static final String SOME_HOLDING_MOVE_HASH = "4e1f0a6b2f3c1d7e9a8b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b7c6d5e4f";
  public static final CryptoAmount SOME_MOVED_AMOUNT = new CryptoAmount(new BigDecimal("0.4999"), Asset.BTC);
  public static final CryptoAmount SOME_HOLDING_MOVE_NETWORK_FEE = new CryptoAmount(new BigDecimal("0.00009"),
    Asset.BTC);
  public static final CryptoAmount SOME_HOLDING_REFUNDED_AMOUNT = new CryptoAmount(new BigDecimal("0.4998"),
    Asset.BTC);
  public static final String SOME_HOLDING_MOVE_REFERENCE = holdingMoveReference(SOME_EXCHANGE_ID);
  public static final String SOME_HOLDING_POSTING_REFERENCE = holdingPostingReference(SOME_EXCHANGE_ID);
  public static final String SOME_HOLDING_REFUND_REFERENCE = holdingRefundReference(SOME_EXCHANGE_ID);

  public static final TransferResult COMPLETED_HOLDING_MOVE = new TransferResult(TransferOutcome.COMPLETED,
    SOME_HOLDING_MOVE_HASH, SOME_HOLDING_MOVE_NETWORK_FEE);
  public static final TransferResult FAILED_HOLDING_MOVE = new TransferResult(TransferOutcome.FAILED, null, null);
  public static final String SOME_HOLDING_REFUND_HASH = "8d3b6f1a2c4e5d7f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b9c0d1e2f";
  public static final TransferResult COMPLETED_HOLDING_REFUND = new TransferResult(TransferOutcome.COMPLETED,
    SOME_HOLDING_REFUND_HASH, SOME_REFUND_NETWORK_FEE);

  public static String holdingMoveReference(UUID exchangeId) {
    return exchangeId + ":HOLDING_MOVE_TRIGGERED";
  }

  public static String holdingPostingReference(UUID exchangeId) {
    return exchangeId + ":HOLDING_POSTING_TRIGGERED";
  }

  public static String holdingRefundReference(UUID exchangeId) {
    return exchangeId + ":HOLDING_REFUND_TRIGGERED";
  }

  public static RequestTransferCommand holdingMoveRequest(UUID exchangeId, AssetCode asset, String amount) {
    return requestTransferCommandBuilder()
      .idempotencyReference(holdingMoveReference(exchangeId))
      .purpose(TransferPurpose.MOVE_TO_HOLDING)
      .exchangeId(exchangeId)
      .asset(asset)
      .amount(new BigDecimal(amount))
      .destinationAddress(null)
      .build();
  }

  public static RequestTransferCommand holdingRefundRequest(UUID exchangeId, AssetCode asset, String amount,
    String refundAddress) {
    return requestTransferCommandBuilder()
      .idempotencyReference(holdingRefundReference(exchangeId))
      .purpose(TransferPurpose.REFUND_FROM_HOLDING)
      .exchangeId(exchangeId)
      .asset(asset)
      .amount(new BigDecimal(amount))
      .destinationAddress(refundAddress)
      .build();
  }

  public static PostingRequestedEvent holdingPosting(UUID exchangeId, com.cryptoswap.ledger.api.model.Asset asset,
    String moved, String withheld, String fee) {
    return postingRequestedEventBuilder()
      .exchangeId(exchangeId)
      .reference(holdingPostingReference(exchangeId))
      .description("Move to the holding wallet")
      .entries(List.of(debit(Account.HOLDING_WALLET, asset, moved), credit(Account.CUSTODY, asset, moved),
        debit(Account.OWED_TO_GUESTS, asset, withheld), credit(Account.NETWORK_FEES, asset, withheld),
        debit(Account.NETWORK_FEES, asset, fee), credit(Account.CUSTODY, asset, fee)))
      .build();
  }

  public static Exchange holdingMovingExchange() {
    return refundAddressMissingExchange().requestHoldingMove(SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK)
      .exchange();
  }

  public static Exchange holdingMovedExchange() {
    return moved(holdingMovingExchange(), COMPLETED_HOLDING_MOVE);
  }

  public static Exchange holdingMoveRefusedExchange() {
    return moved(holdingMovingExchange(), FAILED_HOLDING_MOVE);
  }

  public static Exchange holdingMoveTimedOutExchange() {
    return holdingMovingExchange().failHoldingMove(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  public static Exchange holdingMoveUnrequestedExchange() {
    return refundAddressMissingExchange().failHoldingMoveRequest(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  public static Exchange holdingPostingExchange() {
    return holdingMovedExchange().requestHoldingPosting(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  public static Exchange holdingPostedExchange() {
    var posting = holdingPostingExchange();
    return new ExchangeStateUpdater().apply(posting, posting.holdingPostingSteps(PostingOutcome.POSTED,
      SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();
  }

  public static Exchange holdingPostingFailedExchange() {
    return holdingPostingExchange().failHoldingPosting(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  public static Exchange uniqueHoldingPostedExchange() {
    var moving = uniqueRefundAddressMissingExchange().requestHoldingMove(SOME_REFUND_FEE_ESTIMATE,
      SOME_HOLDING_MOVE_CLOCK).exchange();
    var posting = moved(moving, COMPLETED_HOLDING_MOVE).requestHoldingPosting(SOME_HOLDING_MOVE_CLOCK).exchange();
    return new ExchangeStateUpdater().apply(posting, posting.holdingPostingSteps(PostingOutcome.POSTED,
      SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();
  }

  public static Exchange uniqueHoldingHeldExchange() {
    return uniqueHoldingPostedExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
  }

  public static Exchange uniqueHoldingMoveFailedWithHeldAddressExchange() {
    return uniqueRefundAddressMissingExchange().requestHoldingMove(SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK)
      .exchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange()
      .failHoldingMove(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  public static Exchange holdingHeldExchange() {
    return holdingPostedExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
  }

  public static Exchange holdingClaimedExchange() {
    return holdingHeldExchange().decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
  }

  public static Exchange holdingRefusedExchange() {
    return holdingHeldExchange().decideHeldRefundAddress(SOME_HELD_ADDRESS_REFUSAL).exchange();
  }

  public static Exchange holdingRefundingExchange() {
    var claimed = holdingClaimedExchange();
    return new ExchangeStateUpdater().apply(claimed, claimed.refundSteps(SOME_REFUND_REASON,
      SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_REFUND_CLOCK)).getLast().exchange();
  }

  public static Exchange holdingRefundedExchange() {
    var refunding = holdingRefundingExchange();
    return new ExchangeStateUpdater().apply(refunding, refunding.refundResultSteps(COMPLETED_HOLDING_REFUND,
      SOME_HOLDING_REFUND_CLOCK)).getLast().exchange();
  }

  private static Exchange moved(Exchange exchange, TransferResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.holdingMoveResultSteps(result,
      SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();
  }

  public static Exchange tokenRefundAddressMissingExchange(String usdt) {
    return refundAddressMissingExchangeSending(new Pair(Asset.USDT, Asset.ETH), cryptoAmount(usdt, Asset.USDT));
  }

  public static Exchange ethRefundAddressMissingExchange(String eth) {
    return refundAddressMissingExchangeSending(new Pair(Asset.ETH, Asset.BTC), cryptoAmount(eth, Asset.ETH));
  }

  private static Exchange refundAddressMissingExchangeSending(Pair pair, CryptoAmount amount) {
    var limits = new Limits(cryptoAmount("0.000001", pair.send()), cryptoAmount("1000000", pair.send()));
    var estimate = new Estimate(pair, Side.SEND, amount, cryptoAmount("1", pair.receive()), limits);
    var request = createExchangeBuilder().pair(pair).entered(new EnteredAmount(Side.SEND, amount)).refundAddress(null)
      .build();
    var created = Exchange.createNew(new NewExchange(SOME_EXCHANGE_ID, request, estimate, SOME_DEPOSIT_ADDRESS,
      SOME_IP_KEY), SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
    var confirming = depositSeen(created, seen(amount, 1), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var confirmed = depositSeen(confirming, seen(amount, 12), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var posted = posted(confirmed.requestPosting(SOME_POSTING_CLOCK).exchange(), PostingOutcome.POSTED).getLast()
      .exchange();
    var screened = screened(posted.requestScreening(SOME_SCREENING_CLOCK).exchange(), ScreeningDecision.PROCEED)
      .getLast().exchange();
    return screened.stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  private static SeenDeposit seen(CryptoAmount amount, int confirmations) {
    return new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, amount, confirmations);
  }
}

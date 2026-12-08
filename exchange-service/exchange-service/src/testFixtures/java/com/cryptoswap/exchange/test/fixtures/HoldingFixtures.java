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
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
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

// The fixtures' Exchange in Refund Pending with no Refund Address, its 0.5 BTC deposit moved to the holding wallet
// seven days after it entered Refund Pending (#34): the fee estimate of 0.0001 BTC is withheld and 0.4999 BTC moved,
// and custody-service reports a fee of 0.00009 BTC. A Refund Address given later is refunded from the holding wallet,
// 0.4998 BTC with the same fee estimate. Each walks the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class HoldingFixtures {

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

  // custody-service's results for the fixtures' move: confirmed with its hash and fee, or failed with nothing sent.
  public static final TransferResult COMPLETED_HOLDING_MOVE = new TransferResult(TransferOutcome.COMPLETED,
    SOME_HOLDING_MOVE_HASH, SOME_HOLDING_MOVE_NETWORK_FEE);
  public static final TransferResult FAILED_HOLDING_MOVE = new TransferResult(TransferOutcome.FAILED, null, null);

  public static String holdingMoveReference(UUID exchangeId) {
    return exchangeId + ":HOLDING_MOVE_TRIGGERED";
  }

  public static String holdingPostingReference(UUID exchangeId) {
    return exchangeId + ":HOLDING_POSTING_TRIGGERED";
  }

  public static String holdingRefundReference(UUID exchangeId) {
    return exchangeId + ":HOLDING_REFUND_TRIGGERED";
  }

  // The transfer request custody-service receives to move an Exchange's deposit to the holding wallet: no address.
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

  // The transfer request custody-service receives to refund a moved deposit from the holding wallet.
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

  // The Posting request ledger-service receives for an Exchange's confirmed BTC or ETH move: the amount moved goes from
  // custody to the holding wallet, the amount withheld leaves what is owed to the Guest against the network fee, and
  // the fee custody-service reported is paid from custody, all in the deposit's Asset.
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

  // The fixtures' Exchange once its move to the holding wallet is requested.
  public static Exchange holdingMovingExchange() {
    return refundAddressMissingExchange().requestHoldingMove(SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK)
      .exchange();
  }

  // The fixtures' Exchange once custody-service confirmed its move.
  public static Exchange holdingMovedExchange() {
    return moved(holdingMovingExchange(), COMPLETED_HOLDING_MOVE);
  }

  // The fixtures' Exchange once custody-service reported its move failed.
  public static Exchange holdingMoveRefusedExchange() {
    return moved(holdingMovingExchange(), FAILED_HOLDING_MOVE);
  }

  // The fixtures' Exchange once no result for its move came in time.
  public static Exchange holdingMoveTimedOutExchange() {
    return holdingMovingExchange().failHoldingMove(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  // The fixtures' Exchange stopped for an operator because its move could not be requested.
  public static Exchange holdingMoveUnrequestedExchange() {
    return refundAddressMissingExchange().failHoldingMoveRequest(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  // The fixtures' Exchange once its move's Posting is requested.
  public static Exchange holdingPostingExchange() {
    return holdingMovedExchange().requestHoldingPosting(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  // The fixtures' Exchange once ledger-service recorded its move.
  public static Exchange holdingPostedExchange() {
    var posting = holdingPostingExchange();
    return new ExchangeStateUpdater().apply(posting, posting.holdingPostingSteps(PostingOutcome.POSTED,
      SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();
  }

  // The fixtures' Exchange once its move's Posting was refused or not answered in time.
  public static Exchange holdingPostingFailedExchange() {
    return holdingPostingExchange().failHoldingPosting(SOME_HOLDING_MOVE_CLOCK).exchange();
  }

  // The fixtures' Exchange whose deposit is in the holding wallet once the Guest gave the fixtures' Refund Address.
  public static Exchange holdingClaimedExchange() {
    return holdingPostedExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
  }

  // The fixtures' Exchange once its refund from the holding wallet is requested.
  public static Exchange holdingRefundingExchange() {
    var claimed = holdingClaimedExchange();
    return new ExchangeStateUpdater().apply(claimed, claimed.refundSteps(SOME_REFUND_REASON,
      SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_REFUND_CLOCK)).getLast().exchange();
  }

  private static Exchange moved(Exchange exchange, TransferResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.holdingMoveResultSteps(result,
      SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();
  }

  // The fixtures' Exchange in Refund Pending with no Refund Address, as if its pair sent USDT and its deposit was the
  // amount of USDT given (#34).
  public static Exchange tokenRefundAddressMissingExchange(String usdt) {
    return refundAddressMissingExchangeSending(new Pair(Asset.USDT, Asset.ETH), cryptoAmount(usdt, Asset.USDT));
  }

  // The fixtures' Exchange in Refund Pending with no Refund Address, as if its pair sent ETH and its deposit was the
  // amount of ETH given (#34).
  public static Exchange ethRefundAddressMissingExchange(String eth) {
    return refundAddressMissingExchangeSending(new Pair(Asset.ETH, Asset.BTC), cryptoAmount(eth, Asset.ETH));
  }

  // An Exchange in Refund Pending with no Refund Address, as the fixtures' would be had it sent this Asset and its
  // deposit been this amount, built through its lifecycle.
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

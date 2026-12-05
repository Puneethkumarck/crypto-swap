package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIME;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.uniqueScreeningExchange;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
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

// The fixtures' Exchange refunded to its Refund Address five minutes after its screening, because its 0.5 BTC deposit
// is outside the pair's limits (#30): the fee estimate of 0.0001 BTC is withheld and 0.4999 BTC sent; custody-service
// reports a fee of 0.00009 BTC. The refund and its Posting, each requested, completed and failed, and the Stages that
// stop the Exchange with no transfer, and Refund Pending (#31). Each walks the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class RefundFixtures {

  public static final Instant SOME_REFUND_TIME = SOME_SCREENING_TIME.plus(Duration.ofMinutes(5));
  public static final Clock SOME_REFUND_CLOCK = Clock.fixed(SOME_REFUND_TIME, ZoneOffset.UTC);
  public static final Duration SOME_REFUND_TIMEOUT = Duration.ofHours(2);
  public static final RefundReason SOME_REFUND_REASON = RefundReason.AMOUNT_OUTSIDE_LIMITS;

  public static final String SOME_REFUND_HASH = "9b0fc92260312ce44e74ef369f5c66bbb85848f2eddd5a7a1cde251e54ccfdd5";
  public static final CryptoAmount SOME_REFUND_FEE_ESTIMATE = new CryptoAmount(new BigDecimal("0.0001"), Asset.BTC);
  public static final CryptoAmount SOME_REFUNDED_AMOUNT = new CryptoAmount(new BigDecimal("0.4999"), Asset.BTC);
  public static final CryptoAmount SOME_REFUND_NETWORK_FEE = new CryptoAmount(new BigDecimal("0.00009"), Asset.BTC);
  public static final String SOME_REFUND_REFERENCE = refundReference(SOME_EXCHANGE_ID);
  // An operator's Refund Address orders (#42): the first puts OTHER_REFUND_ADDRESS on file, the second
  // SOME_REFUND_ADDRESS, each under its own Idempotency-Key.
  public static final String SOME_OPERATOR_REFUND_REASON = "Guest lost the link";
  public static final RefundAddressOrder SOME_REFUND_ADDRESS_ORDER = new RefundAddressOrder("ops-refund-1",
    OTHER_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON);
  public static final RefundAddressOrder OTHER_REFUND_ADDRESS_ORDER = new RefundAddressOrder("ops-refund-2",
    SOME_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON);
  public static final String SOME_REFUND_POSTING_REFERENCE = refundPostingReference(SOME_EXCHANGE_ID);

  // custody-service's results for the fixtures' refund: confirmed with its hash and fee, or failed with nothing sent.
  public static final TransferResult COMPLETED_REFUND = new TransferResult(TransferOutcome.COMPLETED,
    SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE);
  public static final TransferResult FAILED_REFUND = new TransferResult(TransferOutcome.FAILED, null, null);

  // The reference of an Exchange's refund request: the Exchange ID and the Stage that publishes it.
  public static String refundReference(UUID exchangeId) {
    return exchangeId + ":REFUND_TRIGGERED";
  }

  // The reference of an Exchange's refund Posting request.
  public static String refundPostingReference(UUID exchangeId) {
    return exchangeId + ":REFUND_POSTING_TRIGGERED";
  }

  // The transfer request custody-service receives to refund an Exchange's deposit to its Refund Address.
  public static RequestTransferCommand refundRequest(UUID exchangeId, AssetCode asset, String amount,
    String refundAddress) {
    return refundRequest(refundReference(exchangeId), exchangeId, asset, amount, refundAddress);
  }

  // As above, under this reference: an unapproved refund's is {exchangeId}:UNAPPROVED_REFUND_TRIGGERED (#32).
  public static RequestTransferCommand refundRequest(String reference, UUID exchangeId, AssetCode asset, String amount,
    String refundAddress) {
    return requestTransferCommandBuilder()
      .idempotencyReference(reference)
      .purpose(TransferPurpose.REFUND)
      .exchangeId(exchangeId)
      .asset(asset)
      .amount(new BigDecimal(amount))
      .destinationAddress(refundAddress)
      .build();
  }

  // The Posting request ledger-service receives for an Exchange's confirmed BTC or ETH refund: the deposit leaves what
  // is owed to the Guest, the amount sent leaves custody, the amount withheld is kept against the network fee, and the
  // fee custody-service reported is paid from custody, all in the deposit's Asset.
  public static PostingRequestedEvent refundPosting(UUID exchangeId, com.cryptoswap.ledger.api.model.Asset asset,
    String deposit, String sent, String withheld, String fee) {
    return postingRequestedEventBuilder()
      .exchangeId(exchangeId)
      .reference(refundPostingReference(exchangeId))
      .description("Refund to the Guest")
      .entries(List.of(debit(Account.OWED_TO_GUESTS, asset, deposit), credit(Account.CUSTODY, asset, sent),
        credit(Account.NETWORK_FEES, asset, withheld), debit(Account.NETWORK_FEES, asset, fee),
        credit(Account.CUSTODY, asset, fee)))
      .build();
  }

  // Every change entering the refund makes to the Exchange at the fixtures' refund time, as the handler applies them.
  public static List<ExchangeChangeResult> refundEntered(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.refundSteps(SOME_REFUND_REASON,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_CLOCK));
  }

  // Every change custody-service's result makes to the Exchange at the fixtures' refund time.
  public static List<ExchangeChangeResult> refunded(Exchange exchange, TransferResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.refundResultSteps(result, SOME_REFUND_CLOCK));
  }

  // The fixtures' Exchange once its refund is requested, in Failed.
  public static Exchange refundingExchange() {
    return refundEntered(screenedExchange()).getLast().exchange();
  }

  // The fixtures' Exchange once custody-service confirmed its refund, in Refunded.
  public static Exchange refundedExchange() {
    return refunded(refundingExchange(), COMPLETED_REFUND).getLast().exchange();
  }

  // The fixtures' Exchange once custody-service reported its refund failed.
  public static Exchange refundRefusedExchange() {
    return refunded(refundingExchange(), FAILED_REFUND).getLast().exchange();
  }

  // The fixtures' Exchange once no refund result came in time.
  public static Exchange refundTimedOutExchange() {
    return refundingExchange().failRefund(SOME_REFUND_CLOCK).exchange();
  }

  // The fixtures' Exchange stopped for an operator because its refund could not be requested: the fee could not be
  // read.
  public static Exchange refundUnrequestedExchange() {
    return screenedExchange().failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  // The fixtures' Exchange whose deposit is no larger than the fee, so nothing is refunded.
  public static Exchange refundUnavailableExchange() {
    return screenedExchange().stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  // The fixtures' Exchange created with no Refund Address, in Refund Pending until the Guest gives one (#31).
  public static Exchange refundAddressMissingExchange() {
    return screenedExchangeWithoutRefundAddress().stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_CLOCK)
      .exchange();
  }

  // The fixtures' Exchange in Refund Pending once the Guest gave the fixtures' Refund Address with the fixtures' key,
  // before its refund is requested.
  public static Exchange refundAddressGivenExchange() {
    return refundAddressMissingExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
  }

  // The fixtures' Exchange in Refund Pending once an operator gave SOME_REFUND_ADDRESS_ORDER for it (#42), before its
  // refund is requested.
  public static Exchange operatorRefundAddressGivenExchange() {
    return refundAddressMissingExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
  }

  // The fixtures' Exchange screened clear with no Refund Address on file (it is optional, #3): created without one and
  // taken through the same deposit, Posting and screening as screenedExchange.
  public static Exchange screenedExchangeWithoutRefundAddress() {
    return screenedWithoutRefundAddress(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY);
  }

  private static Exchange screenedWithoutRefundAddress(UUID exchangeId, IdempotencyKey key) {
    var request = createExchangeBuilder().idempotencyKey(key).refundAddress(null).build();
    var created = Exchange.createNew(new NewExchange(exchangeId, request, BTC_ETH_SEND_ESTIMATE,
      SOME_DEPOSIT_ADDRESS, SOME_IP_KEY), SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
    var confirming = depositSeen(created, seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var confirmed = depositSeen(confirming, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var posted = posted(confirmed.requestPosting(SOME_POSTING_CLOCK).exchange(), PostingOutcome.POSTED).getLast()
      .exchange();
    return screened(posted.requestScreening(SOME_SCREENING_CLOCK).exchange(), ScreeningDecision.PROCEED).getLast()
      .exchange();
  }

  // An Exchange of its own, screened clear and its refund to the Refund Address requested, for tests that write it.
  public static Exchange uniqueRefundingExchange() {
    var screened = screened(uniqueScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
    return refundEntered(screened).getLast().exchange();
  }

  // An Exchange of its own, screened clear and stopped with nothing to refund, for tests that write it.
  public static Exchange uniqueRefundUnavailableExchange() {
    var screened = screened(uniqueScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
    return screened.stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  // An Exchange of its own, created with no Refund Address and in Refund Pending, for tests that write it.
  public static Exchange uniqueRefundAddressMissingExchange() {
    return screenedWithoutRefundAddress(Exchange.newExchangeId(), new IdempotencyKey(UUID.randomUUID()))
      .stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  // The fixtures' Exchange once its refund's Posting is requested.
  public static Exchange refundPostingExchange() {
    return refundedExchange().requestRefundPosting(SOME_REFUND_CLOCK).exchange();
  }

  // The fixtures' Exchange once ledger-service recorded its refund.
  public static Exchange refundPostedExchange() {
    return new ExchangeStateUpdater().apply(refundPostingExchange(), refundPostingExchange().refundPostingSteps(
      PostingOutcome.POSTED, SOME_REFUND_CLOCK)).getLast().exchange();
  }

  // The fixtures' Exchange once its refund's Posting was refused or not answered in time.
  public static Exchange refundPostingFailedExchange() {
    return refundPostingExchange().failRefundPosting(SOME_REFUND_CLOCK).exchange();
  }
}

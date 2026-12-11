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
  public static final String SOME_OPERATOR_REFUND_REASON = "Guest lost the link";
  public static final RefundAddressOrder SOME_REFUND_ADDRESS_ORDER = new RefundAddressOrder("ops-refund-1",
    OTHER_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON);
  public static final RefundAddressOrder OTHER_REFUND_ADDRESS_ORDER = new RefundAddressOrder("ops-refund-2",
    SOME_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON);
  public static final String SOME_REFUND_POSTING_REFERENCE = refundPostingReference(SOME_EXCHANGE_ID);

  public static final TransferResult COMPLETED_REFUND = new TransferResult(TransferOutcome.COMPLETED,
    SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE);
  public static final TransferResult FAILED_REFUND = new TransferResult(TransferOutcome.FAILED, null, null);

  public static String refundReference(UUID exchangeId) {
    return exchangeId + ":REFUND_TRIGGERED";
  }

  public static String refundPostingReference(UUID exchangeId) {
    return exchangeId + ":REFUND_POSTING_TRIGGERED";
  }

  public static RequestTransferCommand refundRequest(UUID exchangeId, AssetCode asset, String amount,
    String refundAddress) {
    return refundRequest(refundReference(exchangeId), exchangeId, asset, amount, refundAddress);
  }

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

  public static List<ExchangeChangeResult> refundEntered(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.refundSteps(SOME_REFUND_REASON,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_CLOCK));
  }

  public static List<ExchangeChangeResult> refunded(Exchange exchange, TransferResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.refundResultSteps(result, SOME_REFUND_CLOCK));
  }

  public static Exchange refundingExchange() {
    return refundEntered(screenedExchange()).getLast().exchange();
  }

  public static Exchange refundedExchange() {
    return refunded(refundingExchange(), COMPLETED_REFUND).getLast().exchange();
  }

  public static Exchange refundRefusedExchange() {
    return refunded(refundingExchange(), FAILED_REFUND).getLast().exchange();
  }

  public static Exchange refundTimedOutExchange() {
    return refundingExchange().failRefund(SOME_REFUND_CLOCK).exchange();
  }

  public static Exchange refundUnrequestedExchange() {
    return screenedExchange().failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  public static Exchange refundUnavailableExchange() {
    return screenedExchange().stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  public static Exchange refundAddressMissingExchange() {
    return screenedExchangeWithoutRefundAddress().stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_CLOCK)
      .exchange();
  }

  public static Exchange refundAddressGivenExchange() {
    return refundAddressMissingExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
  }

  public static Exchange operatorRefundAddressGivenExchange() {
    return refundAddressMissingExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
  }

  public static Exchange screenedExchangeWithoutRefundAddress() {
    return screenedWithoutRefundAddress(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY);
  }

  public static Exchange screenedExchangeWithoutRefundAddress(ScreeningDecision decision) {
    return screenedWithoutRefundAddress(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, decision);
  }

  private static Exchange screenedWithoutRefundAddress(UUID exchangeId, IdempotencyKey key) {
    return screenedWithoutRefundAddress(exchangeId, key, ScreeningDecision.PROCEED);
  }

  private static Exchange screenedWithoutRefundAddress(UUID exchangeId, IdempotencyKey key,
    ScreeningDecision decision) {
    var request = createExchangeBuilder().idempotencyKey(key).refundAddress(null).build();
    var created = Exchange.createNew(new NewExchange(exchangeId, request, BTC_ETH_SEND_ESTIMATE,
      SOME_DEPOSIT_ADDRESS, SOME_IP_KEY), SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
    var confirming = depositSeen(created, seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var confirmed = depositSeen(confirming, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var posted = posted(confirmed.requestPosting(SOME_POSTING_CLOCK).exchange(), PostingOutcome.POSTED).getLast()
      .exchange();
    return screened(posted.requestScreening(SOME_SCREENING_CLOCK).exchange(), decision).getLast().exchange();
  }

  public static Exchange uniqueRefundingExchange() {
    var screened = screened(uniqueScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
    return refundEntered(screened).getLast().exchange();
  }

  public static Exchange uniqueRefundUnavailableExchange() {
    var screened = screened(uniqueScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
    return screened.stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  public static Exchange uniqueScreenedExchangeWithoutRefundAddress() {
    return screenedWithoutRefundAddress(Exchange.newExchangeId(), new IdempotencyKey(UUID.randomUUID()));
  }

  public static Exchange uniqueRefundAddressMissingExchange() {
    return screenedWithoutRefundAddress(Exchange.newExchangeId(), new IdempotencyKey(UUID.randomUUID()))
      .stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_CLOCK).exchange();
  }

  public static Exchange refundPostingExchange() {
    return refundedExchange().requestRefundPosting(SOME_REFUND_CLOCK).exchange();
  }

  public static Exchange refundPostedExchange() {
    return new ExchangeStateUpdater().apply(refundPostingExchange(), refundPostingExchange().refundPostingSteps(
      PostingOutcome.POSTED, SOME_REFUND_CLOCK)).getLast().exchange();
  }

  public static Exchange refundPostingRefusedExchange() {
    var posting = refundPostingExchange();
    return new ExchangeStateUpdater().apply(posting, posting.refundPostingSteps(PostingOutcome.REFUSED,
      SOME_REFUND_CLOCK)).getLast().exchange();
  }

  public static Exchange refundPostingFailedExchange() {
    return refundPostingExchange().failRefundPosting(SOME_REFUND_CLOCK).exchange();
  }
}

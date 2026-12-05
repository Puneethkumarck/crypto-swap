package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIME;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.uniqueScreeningExchange;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalThreshold;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

// Awaiting Approval for the fixtures' Exchange (#32), created to send 0.5 BTC for an Estimate of 9.93905 ETH and
// screened clear on a 0.5 BTC deposit: a minute after the screening, the fresh Estimate for 0.5 BTC is 9.7 ETH, more
// than 2% below the 9.93905 ETH expected, so it waits for the Guest's answer for 24 hours. The Guest answers a minute
// later, and a refund after a decline or a timeout is requested at the refunds' time. Each walks the real state
// machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class ApprovalFixtures {

  public static final ApprovalThreshold SOME_APPROVAL_THRESHOLD = new ApprovalThreshold(new BigDecimal("0.02"));
  public static final ApprovalTimeout SOME_APPROVAL_TIMEOUT = new ApprovalTimeout(Duration.ofHours(24));
  public static final Instant SOME_APPROVAL_TIME = SOME_SCREENING_TIME.plus(Duration.ofMinutes(1));
  public static final Clock SOME_APPROVAL_CLOCK = Clock.fixed(SOME_APPROVAL_TIME, ZoneOffset.UTC);
  public static final Instant SOME_APPROVAL_DEADLINE = SOME_APPROVAL_TIME.plus(Duration.ofHours(24));
  public static final Instant SOME_ANSWER_TIME = SOME_APPROVAL_TIME.plus(Duration.ofMinutes(1));
  public static final Clock SOME_ANSWER_CLOCK = Clock.fixed(SOME_ANSWER_TIME, ZoneOffset.UTC);
  // The deadline itself: an answer is no longer wanted from then on.
  public static final Clock SOME_DEADLINE_CLOCK = Clock.fixed(SOME_APPROVAL_DEADLINE, ZoneOffset.UTC);
  public static final IdempotencyKey SOME_APPROVAL_KEY = IdempotencyKey.parse("3f7b1c9e-2d4a-4e8b-9c6f-1a2b3c4d5e6f");
  public static final IdempotencyKey OTHER_APPROVAL_KEY = IdempotencyKey.parse("8c2e4f6a-1b3d-4c5e-8f7a-9b0c1d2e3f4a");

  // 9.7 ETH: more than 2% below the 9.93905 ETH expected for the 0.5 BTC received (the lowest within is 9.740269).
  public static final CryptoAmount DRIFTED_RECEIVE = new CryptoAmount(new BigDecimal("9.7"), Asset.ETH);
  // 9.8 ETH: within 2% of the 9.93905 ETH expected.
  public static final CryptoAmount WITHIN_THRESHOLD_RECEIVE = new CryptoAmount(new BigDecimal("9.8"), Asset.ETH);
  // Exactly 2% below the 9.93905 ETH expected: 9.93905 x 0.98.
  public static final CryptoAmount AT_THRESHOLD_RECEIVE = new CryptoAmount(new BigDecimal("9.740269"), Asset.ETH);

  // The reference of the refund of an Exchange whose new Estimate was declined or not answered in time.
  public static String unapprovedRefundReference(UUID exchangeId) {
    return exchangeId + ":UNAPPROVED_REFUND_TRIGGERED";
  }

  public static final String SOME_UNAPPROVED_REFUND_REFERENCE = unapprovedRefundReference(SOME_EXCHANGE_ID);

  // The fixtures' Exchange expired with no deposit, then screened clear on a late 0.5 BTC deposit: its original
  // Estimate is still the one made at creation.
  public static Exchange lateDepositScreenedExchange() {
    var confirming = depositSeen(expiredExchange(), seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var confirmed = depositSeen(confirming, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast().exchange();
    var posted = posted(confirmed.requestPosting(SOME_POSTING_CLOCK).exchange(), PostingOutcome.POSTED).getLast()
      .exchange();
    return screened(posted.requestScreening(SOME_SCREENING_CLOCK).exchange(), ScreeningDecision.PROCEED).getLast()
      .exchange();
  }

  // An Exchange of its own, screened clear, in Awaiting Approval once the fixtures' fresh Estimate drifted at the
  // clock's time, so its deadline is 24 hours from then: for tests that write it and answer it through the service.
  public static Exchange uniqueAwaitingApprovalExchange(Clock clock) {
    return screened(uniqueScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange()
      .awaitApproval(DRIFTED_RECEIVE, SOME_APPROVAL_TIMEOUT, clock).exchange();
  }

  // The fixtures' Exchange in Awaiting Approval, with the fixtures' Refund Address on file.
  public static Exchange awaitingApprovalExchange() {
    return awaitingApproval(screenedExchange());
  }

  // The fixtures' Exchange in Awaiting Approval with no Refund Address on file.
  public static Exchange awaitingApprovalExchangeWithoutRefundAddress() {
    return awaitingApproval(screenedExchangeWithoutRefundAddress());
  }

  // The screened Exchange once the fixtures' fresh Estimate drifted.
  public static Exchange awaitingApproval(Exchange screened) {
    return screened.awaitApproval(DRIFTED_RECEIVE, SOME_APPROVAL_TIMEOUT, SOME_APPROVAL_CLOCK).exchange();
  }

  // The fixtures' Exchange once the Guest approved the new Estimate with the fixtures' key.
  public static Exchange approvedExchange() {
    return answered(awaitingApprovalExchange(), ApprovalAnswer.APPROVED);
  }

  // The fixtures' Exchange once the Guest declined the new Estimate with the fixtures' key.
  public static Exchange declinedExchange() {
    return answered(awaitingApprovalExchange(), ApprovalAnswer.DECLINED);
  }

  // The fixtures' Exchange with no Refund Address once the Guest declined the new Estimate.
  public static Exchange declinedExchangeWithoutRefundAddress() {
    return answered(awaitingApprovalExchangeWithoutRefundAddress(), ApprovalAnswer.DECLINED);
  }

  // The Exchange in Awaiting Approval once the Guest gave the answer with the fixtures' key.
  public static Exchange answered(Exchange awaiting, ApprovalAnswer answer) {
    return awaiting.answerApproval(answer, SOME_APPROVAL_KEY, SOME_ANSWER_CLOCK).exchange();
  }

  // The fixtures' Exchange once its deadline passed with no answer.
  public static Exchange timedOutApprovalExchange() {
    return awaitingApprovalExchange().closeApproval(SOME_DEADLINE_CLOCK).exchange();
  }

  // Every change entering the refund of a declined Exchange makes, at the refunds' time.
  public static List<ExchangeChangeResult> unapprovedRefundEntered(Exchange declined) {
    return new ExchangeStateUpdater().apply(declined, declined.refundSteps(RefundReason.ESTIMATE_DECLINED,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_CLOCK));
  }

  // The fixtures' Exchange once the refund after its deadline passed with no answer is requested, in Refund Pending.
  public static Exchange timedOutRefundingExchange() {
    var timedOut = timedOutApprovalExchange();
    return new ExchangeStateUpdater().apply(timedOut, timedOut.refundSteps(RefundReason.APPROVAL_TIMED_OUT,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_CLOCK)).getLast().exchange();
  }

  // The fixtures' Exchange once the refund after its decline is requested, in Refund Pending.
  public static Exchange unapprovedRefundingExchange() {
    return unapprovedRefundEntered(declinedExchange()).getLast().exchange();
  }
}

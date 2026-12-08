package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIME;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.uniqueScreeningExchange;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

@NoArgsConstructor(access = PRIVATE)
public final class ReviewFixtures {

  public static final Instant SOME_REVIEW_TIME = SOME_SCREENING_TIME.plus(Duration.ofHours(2));
  public static final Clock SOME_REVIEW_CLOCK = Clock.fixed(SOME_REVIEW_TIME, ZoneOffset.UTC);
  public static final String SOME_REVIEW_KEY = "review-1";
  public static final String SOME_REVIEW_REASON = "Source of funds checked";
  public static final ReviewOrder SOME_RELEASE_ORDER = reviewOrder(ReviewOutcome.RELEASE);
  public static final ReviewOrder SOME_REFUND_ORDER = reviewOrder(ReviewOutcome.REFUND);

  public static ReviewOrder reviewOrder(ReviewOutcome outcome) {
    return reviewOrder(SOME_REVIEW_KEY, outcome);
  }

  public static ReviewOrder reviewOrder(String key, ReviewOutcome outcome) {
    return new ReviewOrder(key, outcome, SOME_REVIEW_REASON);
  }

  public static Exchange reviewReleasedExchange() {
    return decided(heldExchange(), SOME_RELEASE_ORDER);
  }

  public static Exchange reviewRefusedExchange() {
    return decided(heldExchange(), SOME_REFUND_ORDER);
  }

  public static Exchange reviewRefusedExchangeWithoutRefundAddress() {
    return decided(screenedExchangeWithoutRefundAddress(ScreeningDecision.HOLD), SOME_REFUND_ORDER);
  }

  public static Exchange reviewRefundingExchange() {
    var refused = reviewRefusedExchange();
    return new ExchangeStateUpdater().apply(refused, refused.refundSteps(RefundReason.REVIEW_REFUSED,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_CLOCK)).getLast().exchange();
  }

  public static Exchange reviewRefusedExchangeAwaitingRefundAddress() {
    return reviewRefusedExchangeWithoutRefundAddress().stopWithoutRefundAddress(RefundReason.REVIEW_REFUSED,
      SOME_REFUND_CLOCK).exchange();
  }

  public static Exchange uniqueHeldExchange() {
    return screened(uniqueScreeningExchange(), ScreeningDecision.HOLD).getLast().exchange();
  }

  public static Exchange decided(Exchange held, ReviewOrder order) {
    return held.decideReview(order, SOME_REVIEW_CLOCK).exchange();
  }
}

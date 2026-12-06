package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.declinedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOut;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.uniquePayingOutExchange;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenLifetime;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeLinks;
import lombok.NoArgsConstructor;
import java.net.URI;
import java.time.Duration;

// The Notifier's links on the test profiles' website origin, and two action tokens of the shape the website's secret
// has (#41).
@NoArgsConstructor(access = PRIVATE)
public final class NoticeFixtures {

  public static final String SOME_WEBSITE_URL = "https://crypto-swap.test";
  public static final NoticeLinks SOME_NOTICE_LINKS = new NoticeLinks(URI.create(SOME_WEBSITE_URL));
  public static final ActionToken SOME_ACTION_TOKEN = new ActionToken("tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
  public static final ActionTokenLifetime SOME_ACTION_TOKEN_LIFETIME = new ActionTokenLifetime(Duration.ofDays(7));
  public static final ActionToken OTHER_ACTION_TOKEN = new ActionToken("tokn-BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB");

  // An Exchange of its own, paid out and Finished, for tests that write it.
  public static Exchange uniqueFinishedExchange() {
    return paidOut(uniquePayingOutExchange(), COMPLETED_PAYOUT).getLast().exchange();
  }

  // The fixtures' Exchange with no Refund Address, its new Estimate declined, in Refund Pending for an address.
  public static Exchange declinedExchangeAwaitingRefundAddress() {
    return declinedExchangeWithoutRefundAddress().stopWithoutRefundAddress(RefundReason.ESTIMATE_DECLINED,
      SOME_ANSWER_CLOCK).exchange();
  }
}

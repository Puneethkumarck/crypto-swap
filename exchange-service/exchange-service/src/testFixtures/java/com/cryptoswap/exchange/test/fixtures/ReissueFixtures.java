package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;

import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkOrder;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import java.util.UUID;

// An operator's reissue of an Exchange's action link (#43).
public final class ReissueFixtures {

  public static final String SOME_REISSUE_EMAIL = "guest.new@example.com";
  public static final String SOME_REISSUE_REASON = "Deposit checked with the Guest";
  public static final String SOME_REISSUE_MESSAGE_ID = "0f2a6c1e-5b7d-4e8a-9c3f-1d2e3f4a5b6c";
  public static final ActionLinkOrder SOME_ACTION_LINK_ORDER = new ActionLinkOrder("ops-link-1", SOME_REISSUE_EMAIL,
    SOME_REISSUE_REASON);

  private ReissueFixtures() {
  }

  // The order of SOME_ACTION_LINK_ORDER for the Exchange of this internal id, not yet sent.
  public static ActionLinkReissue orderedReissue(UUID exchangeId) {
    return ActionLinkReissue.order(exchangeId, SOME_ACTION_LINK_ORDER, SOME_ACTION_CLOCK);
  }

  // The same order, sent.
  public static ActionLinkReissue sentReissue(UUID exchangeId) {
    return orderedReissue(exchangeId).settle(new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID), SOME_ACTION_CLOCK);
  }
}

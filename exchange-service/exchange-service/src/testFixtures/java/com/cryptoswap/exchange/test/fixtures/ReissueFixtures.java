package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;

import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkOrder;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import java.util.UUID;

// An operator's reissue of an Exchange's action link (#43).
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ReissueFixtures {

  public static final String SOME_REISSUE_KEY = "ops-link-1";
  // The internal id of an Exchange a reissue belongs to, for tests that need no Exchange.
  public static final UUID SOME_REISSUED_EXCHANGE_ID = UUID.fromString("9b1c2d3e-4f5a-4b6c-8d7e-0f1a2b3c4d5e");
  public static final String SOME_REISSUE_EMAIL = "guest.new@example.com";
  public static final String SOME_REISSUE_REASON = "Deposit checked with the Guest";
  public static final String SOME_REISSUE_MESSAGE_ID = "0f2a6c1e-5b7d-4e8a-9c3f-1d2e3f4a5b6c";
  public static final ActionLinkOrder SOME_ACTION_LINK_ORDER = new ActionLinkOrder(SOME_REISSUE_KEY, SOME_REISSUE_EMAIL,
    SOME_REISSUE_REASON);

  // The order of SOME_ACTION_LINK_ORDER for the Exchange of this internal id, not yet sent.
  public static ActionLinkReissue orderedReissue(UUID exchangeId) {
    return ActionLinkReissue.order(exchangeId, SOME_ACTION_LINK_ORDER, SOME_ACTION_CLOCK);
  }

  // The same order, sent.
  public static ActionLinkReissue sentReissue(UUID exchangeId) {
    return orderedReissue(exchangeId).settle(new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID), SOME_ACTION_CLOCK);
  }
}

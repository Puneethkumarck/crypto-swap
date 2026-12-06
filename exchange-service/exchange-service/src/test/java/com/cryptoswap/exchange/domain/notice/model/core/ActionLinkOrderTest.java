package com.cryptoswap.exchange.domain.notice.model.core;

import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_ACTION_LINK_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_REASON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

// An operator's order to reissue an action link (#43).
class ActionLinkOrderTest {

  @Test
  void shouldNameOnlyItsKeyWhenPrinted() {
    // when
    var actual = SOME_ACTION_LINK_ORDER.toString();

    // then
    assertThat(actual).isEqualTo("ActionLinkOrder[idempotencyKey=ops-link-1]");
  }

  @Test
  void shouldRefuseNoKey() {
    // when / then
    assertThatThrownBy(() -> new ActionLinkOrder(null, SOME_REISSUE_EMAIL, SOME_REISSUE_REASON))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("idempotencyKey");
  }

  @Test
  void shouldRefuseNoEmail() {
    // when / then
    assertThatThrownBy(() -> new ActionLinkOrder(SOME_REISSUE_KEY, null, SOME_REISSUE_REASON))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("email");
  }

  @Test
  void shouldRefuseNoReason() {
    // when / then
    assertThatThrownBy(() -> new ActionLinkOrder(SOME_REISSUE_KEY, SOME_REISSUE_EMAIL, null))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("reason");
  }
}

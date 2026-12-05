package com.cryptoswap.exchange.domain.notice.model.core;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_TIME;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_ACTION_LINK_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_MESSAGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.orderedReissue;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.sentReissue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

// An operator's reissue of an action link (#43): ordered, then settled once.
class ActionLinkReissueTest {

  private static final UUID SOME_INTERNAL_ID = UUID.fromString("9b1c2d3e-4f5a-4b6c-8d7e-0f1a2b3c4d5e");

  @Test
  void shouldOrderWithNoOutcome() {
    // when
    var actual = ActionLinkReissue.order(SOME_INTERNAL_ID, SOME_ACTION_LINK_ORDER, SOME_ACTION_CLOCK);

    // then
    assertThat(actual).isEqualTo(new ActionLinkReissue(SOME_INTERNAL_ID, "ops-link-1", SOME_REISSUE_EMAIL,
      SOME_REISSUE_REASON, SOME_ACTION_TIME, null, null, null));
  }

  @Test
  void shouldSettleASentEmailWithItsMessageId() {
    // when
    var actual = orderedReissue(SOME_INTERNAL_ID).settle(new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID),
      SOME_ACTION_CLOCK);

    // then
    assertThat(actual).isEqualTo(new ActionLinkReissue(SOME_INTERNAL_ID, "ops-link-1", SOME_REISSUE_EMAIL,
      SOME_REISSUE_REASON, SOME_ACTION_TIME, NoticeOutcome.SENT, SOME_REISSUE_MESSAGE_ID, SOME_ACTION_TIME));
  }

  @Test
  void shouldSettleAnUndeliverableEmail() {
    // when
    var actual = orderedReissue(SOME_INTERNAL_ID).settle(new EmailReceipt.Undeliverable(), SOME_ACTION_CLOCK);

    // then
    assertThat(actual).isEqualTo(new ActionLinkReissue(SOME_INTERNAL_ID, "ops-link-1", SOME_REISSUE_EMAIL,
      SOME_REISSUE_REASON, SOME_ACTION_TIME, NoticeOutcome.UNDELIVERABLE, null, SOME_ACTION_TIME));
  }

  @Test
  void shouldRefuseToSettleTwice() {
    // given
    var sent = sentReissue(SOME_INTERNAL_ID);

    // when / then
    assertThatThrownBy(() -> sent.settle(new EmailReceipt.Undeliverable(), SOME_ACTION_CLOCK))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("The reissue ops-link-1 is already settled");
  }

  @Test
  void shouldBeForTheSameAddressAndReason() {
    // when
    var actual = orderedReissue(SOME_INTERNAL_ID).isFor(SOME_ACTION_LINK_ORDER);

    // then
    assertThat(actual).isTrue();
  }

  @ParameterizedTest
  @MethodSource("otherOrders")
  void shouldNotBeForAnotherAddressOrReason(ActionLinkOrder other) {
    // when
    var actual = orderedReissue(SOME_INTERNAL_ID).isFor(other);

    // then
    assertThat(actual).isFalse();
  }

  static Stream<Arguments> otherOrders() {
    return Stream.of(Arguments.of(new ActionLinkOrder("ops-link-1", "other@example.com", SOME_REISSUE_REASON)),
      Arguments.of(new ActionLinkOrder("ops-link-1", SOME_REISSUE_EMAIL, "Another reason")));
  }

  @Test
  void shouldNeverPrintTheAddress() {
    // when
    var actual = List.of(orderedReissue(SOME_INTERNAL_ID).toString(), SOME_ACTION_LINK_ORDER.toString());

    // then
    assertThat(actual).noneMatch(printed -> printed.contains(SOME_REISSUE_EMAIL));
  }

  @Test
  void shouldRefuseAnOutcomeWithoutItsTime() {
    // when / then
    assertThatThrownBy(() -> new ActionLinkReissue(SOME_INTERNAL_ID, "ops-link-1", SOME_REISSUE_EMAIL,
      SOME_REISSUE_REASON, SOME_ACTION_TIME, NoticeOutcome.UNDELIVERABLE, null, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A settled reissue, and only one, has an outcome and its time");
  }

  @Test
  void shouldRefuseASentReissueWithoutItsMessageId() {
    // when / then
    assertThatThrownBy(() -> new ActionLinkReissue(SOME_INTERNAL_ID, "ops-link-1", SOME_REISSUE_EMAIL,
      SOME_REISSUE_REASON, SOME_ACTION_TIME, NoticeOutcome.SENT, null, SOME_ACTION_TIME))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A sent reissue, and only one, has the vendor's message ID");
  }
}

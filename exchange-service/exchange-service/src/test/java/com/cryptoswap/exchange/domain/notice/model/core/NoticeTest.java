package com.cryptoswap.exchange.domain.notice.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class NoticeTest {

  private static final Instant SOME_TIME = Instant.parse("2026-12-05T10:15:30.123456789Z");

  @Test
  void shouldRecordASentNoticeWithTheVendorsMessageIdToTheMicrosecond() {
    // when
    var actual = Notice.of(SOME_EXCHANGE_ID, NoticeKind.FINISHED, new EmailReceipt.Sent("m-1"), SOME_TIME);

    // then
    assertThat(actual).isEqualTo(new Notice(SOME_EXCHANGE_ID, NoticeKind.FINISHED, NoticeOutcome.SENT, "m-1",
      Instant.parse("2026-12-05T10:15:30.123456Z")));
  }

  @Test
  void shouldRecordAnUndeliverableNoticeWithNoMessageId() {
    // when
    var actual = Notice.of(SOME_EXCHANGE_ID, NoticeKind.FINISHED, new EmailReceipt.Undeliverable(), SOME_TIME);

    // then
    assertThat(actual).isEqualTo(new Notice(SOME_EXCHANGE_ID, NoticeKind.FINISHED, NoticeOutcome.UNDELIVERABLE, null,
      Instant.parse("2026-12-05T10:15:30.123456Z")));
  }

  @Test
  void shouldRefuseASentNoticeWithoutAMessageId() {
    // when / then
    assertThatThrownBy(() -> new Notice(SOME_EXCHANGE_ID, NoticeKind.FINISHED, NoticeOutcome.SENT, null, SOME_TIME))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A sent notice, and only one, has the vendor's message ID");
  }

  @Test
  void shouldRefuseAnUndeliverableNoticeWithAMessageId() {
    // when / then
    assertThatThrownBy(() -> new Notice(SOME_EXCHANGE_ID, NoticeKind.FINISHED, NoticeOutcome.UNDELIVERABLE, "m-1",
      SOME_TIME))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A sent notice, and only one, has the vendor's message ID");
  }
}

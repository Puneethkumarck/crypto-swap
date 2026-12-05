package com.cryptoswap.exchange.infrastructure.db.notice;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueExchangeCreatedFrom;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.notice.NoticeRepository;
import com.cryptoswap.exchange.domain.notice.model.core.Notice;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeOutcome;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// At most one notice of each kind per Exchange (#41).
class NoticeRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  // A time with odd microseconds, as a real clock gives (learnings, #32).
  private static final Instant SOME_TIME = Instant.parse("2026-12-05T10:15:30.946765Z");

  private final NoticeRepository notices;
  private final ExchangeRepository exchanges;

  @Autowired
  NoticeRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, NoticeRepository notices,
    ExchangeRepository exchanges) {
    super(objectMapper);
    this.notices = notices;
    this.exchanges = exchanges;
  }

  @Test
  void shouldReadBackASentNotice() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var notice = new Notice(exchange.id(), NoticeKind.APPROVAL_NEEDED, NoticeOutcome.SENT, "m-1", SOME_TIME);
    notices.record(notice);

    // when
    var actual = notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED);

    // then
    assertThat(actual).contains(notice);
  }

  @Test
  void shouldReadBackAnUndeliverableNotice() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var notice = new Notice(exchange.id(), NoticeKind.FINISHED, NoticeOutcome.UNDELIVERABLE, null, SOME_TIME);
    notices.record(notice);

    // when
    var actual = notices.find(exchange.id(), NoticeKind.FINISHED);

    // then
    assertThat(actual).contains(notice);
  }

  @Test
  void shouldFindNoNoticeOfAnotherKind() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    notices.record(new Notice(exchange.id(), NoticeKind.APPROVAL_NEEDED, NoticeOutcome.SENT, "m-1", SOME_TIME));

    // when
    var actual = notices.find(exchange.id(), NoticeKind.REFUND_ADDRESS_NEEDED);

    // then
    assertThat(actual).isEqualTo(Optional.empty());
  }

  @Test
  void shouldAnswerASecondNoticeOfOneKindAsAlreadyRecordedAndKeepTheFirst() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var first = new Notice(exchange.id(), NoticeKind.FINISHED, NoticeOutcome.SENT, "m-1", SOME_TIME);
    notices.record(first);

    // when
    var actual = notices.record(new Notice(exchange.id(), NoticeKind.FINISHED, NoticeOutcome.SENT, "m-2", SOME_TIME));

    // then
    assertThat(actual).isFalse();
    assertThat(notices.find(exchange.id(), NoticeKind.FINISHED)).contains(first);
  }

  @Test
  void shouldRefuseANoticeOfAnExchangeThatDoesNotExist() {
    // given
    var notice = new Notice(UUID.randomUUID(), NoticeKind.FINISHED, NoticeOutcome.SENT, "m-1", SOME_TIME);

    // when / then
    assertThatThrownBy(() -> notices.record(notice)).isInstanceOf(PersistenceException.class);
  }
}

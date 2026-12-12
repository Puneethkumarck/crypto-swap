package com.cryptoswap.exchange.infrastructure.db.writeoff;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVAL;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_ORIGIN;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOffOfADepositNoExchangeHolds;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.recordWriteOffBuilder;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.refusedAgainWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.rejectedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.retriedReference;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.retriedWriteOff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.writeoff.WriteOffRepository;
import com.cryptoswap.exchange.domain.writeoff.model.WriteOffSummary;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.query.ListWriteOffsQuery;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

class WriteOffRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final WriteOffRepository writeOffs;
  private final JdbcTemplate jdbcTemplate;
  private final TransactionTemplate transaction;

  @Autowired
  WriteOffRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, WriteOffRepository writeOffs,
    JdbcTemplate jdbcTemplate, TransactionTemplate transaction) {
    super(objectMapper);
    this.writeOffs = writeOffs;
    this.jdbcTemplate = jdbcTemplate;
    this.transaction = transaction;
  }

  @BeforeEach
  @AfterEach
  void clearWriteOffs() {
    jdbcTemplate.update("delete from exchange_write_off");
  }

  @Test
  void shouldReadBackAWriteOffWithItsOrdersAndHistoryByEveryKey() {
    // given
    var writeOff = refusedAgainWriteOff();
    writeOffs.save(writeOff);

    // when
    var byPublicId = writeOffs.findByPublicId(writeOff.publicId());
    var byOrigin = writeOffs.findByOrigin(WRITE_OFF_ORIGIN);
    var locked = transaction.execute(status -> writeOffs.getAndLock(writeOff.publicId()));

    // then
    assertThat(byPublicId).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(writeOff);
    assertThat(byOrigin).isEqualTo(byPublicId);
    assertThat(locked).isEqualTo(byPublicId);
  }

  @Test
  void shouldReadBackAWriteOffOfADepositNoExchangeHolds() {
    // given
    var writeOff = pendingWriteOffOfADepositNoExchangeHolds();
    writeOffs.save(writeOff);

    // when
    var actual = writeOffs.findByPublicId(writeOff.publicId());

    // then
    assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(writeOff);
  }

  @Test
  void shouldFindNoWriteOffForAnUnknownOriginOrId() {
    // when
    var byOrigin = writeOffs.findByOrigin("unknown");
    var byPublicId = writeOffs.findByPublicId(UUID.randomUUID());

    // then
    assertThat(byOrigin).isEmpty();
    assertThat(byPublicId).isEmpty();
  }

  @Test
  void shouldRefuseASecondWriteOffOfTheSameOrigin() {
    // given
    writeOffs.save(pendingWriteOff());
    var second = pendingWriteOff();

    // when / then
    assertThatThrownBy(() -> writeOffs.save(second))
      .isInstanceOf(ConcurrentChangeException.class)
      .hasMessage("The write-off %s was changed or recorded at the same moment; send the change again"
        .formatted(WRITE_OFF_ORIGIN));
  }

  @Test
  void shouldTellApartOriginsThatDifferOnlyInCase() {
    // given
    var lower = writeOffs.save(pendingWriteOff(recordWriteOffBuilder().origin("bc1qabc:DROPPED").build()));
    var upper = writeOffs.save(pendingWriteOff(recordWriteOffBuilder().origin("bc1qABC:DROPPED").build()));

    // when
    var actual = java.util.stream.Stream.of("bc1qABC:DROPPED", "bc1qabc:DROPPED")
      .map(origin -> writeOffs.findByOrigin(origin).orElseThrow().publicId()).toList();

    // then
    assertThat(actual).containsExactly(upper.publicId(), lower.publicId());
  }

  @Test
  void shouldRefuseAChangeToAVersionGoneStale() {
    // given
    var saved = writeOffs.save(pendingWriteOff());
    writeOffs.save(saved.ordered(APPROVAL, SOME_DEPOSIT_CLOCK).writeOff());
    var stale = saved.ordered(APPROVAL, SOME_DEPOSIT_CLOCK).writeOff();

    // when / then
    assertThatThrownBy(() -> writeOffs.save(stale))
      .isInstanceOf(ConcurrentChangeException.class)
      .hasMessage("The write-off %s was changed or recorded at the same moment; send the change again"
        .formatted(saved.publicId()));
  }

  @Test
  void shouldListTheWriteOffsNewestFirstWithTheReferenceSentAndTheirLastChange() {
    // given
    var retried = writeOffs.save(retriedWriteOff());
    var later = writeOffs.save(WriteOff.createNew(recordWriteOffBuilder().origin("later").build(),
      Clock.offset(SOME_DEPOSIT_CLOCK, Duration.ofMinutes(1))).writeOff());
    var rejected = writeOffs.save(WriteOff.createNew(recordWriteOffBuilder().origin("earlier").build(),
      Clock.offset(SOME_DEPOSIT_CLOCK, Duration.ofMinutes(-1))).writeOff());

    // when
    var firstPage = writeOffs.findAll(new ListWriteOffsQuery(0, 2));
    var secondPage = writeOffs.findAll(new ListWriteOffsQuery(1, 2));

    // then
    assertThat(firstPage.total()).isEqualTo(3);
    assertThat(firstPage.items()).extracting(WriteOffSummary::publicId)
      .containsExactly(later.publicId(), retried.publicId());
    assertThat(firstPage.items().get(1)).isEqualTo(new WriteOffSummary(retried.publicId(), SOME_EXCHANGE_ID, null,
      WRITE_OFF_AMOUNT, WRITE_OFF_REASON, WRITE_OFF_ORIGIN, retried.entries(), WriteOff.Status.POSTING_TRIGGERED,
      retriedReference(retried, 2), SOME_DEPOSIT_TIME, retried.statusHistory().getLast().changedAt().toInstant()));
    assertThat(secondPage.items()).extracting(WriteOffSummary::publicId).containsExactly(rejected.publicId());
  }

  @Test
  void shouldListARejectedWriteOffWithNoReference() {
    // given
    var rejected = writeOffs.save(rejectedWriteOff());

    // when
    var actual = writeOffs.findAll(new ListWriteOffsQuery(0, 10)).items();

    // then
    assertThat(actual).extracting(WriteOffSummary::status, WriteOffSummary::postingReference)
      .containsExactly(tuple(WriteOff.Status.REJECTED, null));
    assertThat(actual).extracting(WriteOffSummary::publicId).containsExactly(rejected.publicId());
  }

  @Test
  void shouldKeepEveryChangeOfAPostedWriteOff() {
    // given
    var approved = writeOffs.save(pendingWriteOff().ordered(APPROVAL, SOME_DEPOSIT_CLOCK).writeOff());
    var posted = writeOffs.save(approved.posted(PostingOutcome.POSTED, SOME_DROP_CLOCK).writeOff());

    // when
    var actual = writeOffs.findByPublicId(posted.publicId());

    // then
    assertThat(actual).contains(posted);
  }
}

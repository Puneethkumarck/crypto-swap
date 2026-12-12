package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_DEPOSIT_RECEIVED_POSTING;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.ledger.api.model.PostingFixtures.posted;
import static com.cryptoswap.ledger.api.model.PostingFixtures.refused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPosted;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.api.model.RefusalReason;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

class PostingResultMapperTest {

  private final PostingResultMapper mapper = Mappers.getMapper(PostingResultMapper.class);

  @Test
  void shouldMapAPostedResultToTheDomain() {
    // when
    var actual = mapper.toDomain(posted(SOME_DEPOSIT_RECEIVED_POSTING));

    // then
    assertThat(actual).isEqualTo(new DepositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.POSTED));
  }

  @Test
  void shouldMapARefusedResultToTheDomain() {
    // when
    var actual = mapper.toDomain(refused(SOME_DEPOSIT_RECEIVED_POSTING, RefusalReason.UNBALANCED));

    // then
    assertThat(actual).isEqualTo(new DepositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE,
      PostingOutcome.REFUSED));
  }

  @ParameterizedTest
  @CsvSource({"POSTED,POSTED", "REFUSED,REFUSED"})
  void shouldMapEachOutcomeByItsName(com.cryptoswap.ledger.api.model.PostingOutcome outcome,
    PostingOutcome expected) {
    // when
    var actual = mapper.toDomain(outcome);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAResultWithNoExchangeId() {
    // given
    var result = posted(SOME_DEPOSIT_RECEIVED_POSTING.toBuilder().exchangeId(null).build());

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A Posting result has no Exchange ID");
  }

  @Test
  void shouldRefuseAResultWithNoReference() {
    // given
    var result = posted(SOME_DEPOSIT_RECEIVED_POSTING.toBuilder().reference(null).build());

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A Posting result has no reference");
  }

  @Test
  void shouldRefuseAResultWithNoOutcome() {
    // given
    var result = new PostingProcessedEvent(SOME_EXCHANGE_ID, null, SOME_POSTING_REFERENCE, null, null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A Posting result has no outcome");
  }

  @ParameterizedTest
  @CsvSource({"POSTED,POSTED", "REFUSED,REFUSED"})
  void shouldMapAResultForADepositAddressToTheUnassignedDeposit(
    com.cryptoswap.ledger.api.model.PostingOutcome outcome, PostingOutcome expected) {
    // given
    var result = new PostingProcessedEvent(null, UNASSIGNED_ADDRESS, SOME_POSTING_REFERENCE, outcome,
      UUID.randomUUID(), null);

    // when
    var actual = mapper.toUnassigned(result);

    // then
    assertThat(actual).isEqualTo(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, SOME_POSTING_REFERENCE, expected));
  }

  @Test
  void shouldRefuseAnUnassignedResultWithNeitherId() {
    // given
    var result = new PostingProcessedEvent(null, null, SOME_POSTING_REFERENCE,
      com.cryptoswap.ledger.api.model.PostingOutcome.POSTED, UUID.randomUUID(), null);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassigned(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A Posting result has neither an Exchange ID nor a Deposit Address");
  }

  @Test
  void shouldRefuseAnUnassignedResultWithNoReference() {
    // given
    var result = new PostingProcessedEvent(null, UNASSIGNED_ADDRESS, null,
      com.cryptoswap.ledger.api.model.PostingOutcome.POSTED, UUID.randomUUID(), null);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassigned(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A Posting result has no reference");
  }

  @Test
  void shouldRefuseAnUnassignedResultWithNoOutcome() {
    // given
    var result = new PostingProcessedEvent(null, UNASSIGNED_ADDRESS, SOME_POSTING_REFERENCE, null, null, null);

    // when / then
    assertThatThrownBy(() -> mapper.toUnassigned(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("A Posting result has no outcome");
  }

  @ParameterizedTest
  @CsvSource({"POSTED,POSTED", "REFUSED,REFUSED"})
  void shouldMapAWriteOffsResultUnderEitherKey(com.cryptoswap.ledger.api.model.PostingOutcome outcome,
    PostingOutcome expected) {
    // given
    var reference = "7d1f4b2e-9c3a-4e6b-8f05-2a7c9e1d4b63:WRITE_OFF_POSTING_TRIGGERED";
    var result = new PostingProcessedEvent(SOME_EXCHANGE_ID, UNASSIGNED_ADDRESS, reference, outcome,
      UUID.randomUUID(), null);

    // when
    var actual = mapper.toWriteOff(result);

    // then
    assertThat(actual).isEqualTo(new WriteOffPosted(SOME_EXCHANGE_ID, UNASSIGNED_ADDRESS, reference, expected));
  }
}

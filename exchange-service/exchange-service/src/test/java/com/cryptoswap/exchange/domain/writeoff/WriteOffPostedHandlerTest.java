package com.cryptoswap.exchange.domain.writeoff;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.approvedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.firstReference;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingShortfallWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOffOfADepositNoExchangeHolds;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.postedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.retriedReference;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.retriedWriteOff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.WriteOffNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.events.ShortfallWriteOffSettled;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPosted;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class WriteOffPostedHandlerTest {

  @Mock
  private WriteOffRepository writeOffs;

  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private WriteOffPostedHandler handler;

  @BeforeEach
  void setUp() {
    handler = new WriteOffPostedHandler(writeOffs, publisher, SOME_DEPOSIT_CLOCK);
  }

  @Test
  void shouldCompleteAPostedWriteOff() {
    // given
    var approved = approvedWriteOff();
    given(writeOffs.getAndLock(approved.publicId())).willReturn(Optional.of(approved));

    // when
    handler.handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, firstReference(approved), PostingOutcome.POSTED));

    // then
    then(writeOffs).should().save(approved.posted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).writeOff());
  }

  @Test
  void shouldTellTheExchangeItsShortfallIsPosted() {
    // given
    var origin = SOME_EXCHANGE_ID + ":VENUE_RETURN_SHORTFALL";
    var approved = approvedWriteOff(pendingShortfallWriteOff(origin));
    given(writeOffs.getAndLock(approved.publicId())).willReturn(Optional.of(approved));

    // when
    handler.handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, firstReference(approved), PostingOutcome.POSTED));

    // then
    then(publisher).should().publish(new ShortfallWriteOffSettled(approved.publicId(), SOME_EXCHANGE_ID, origin,
      true));
  }

  @Test
  void shouldTellNoExchangeOfAnotherWriteOffsPosting() {
    // given
    var approved = approvedWriteOff();
    given(writeOffs.getAndLock(approved.publicId())).willReturn(Optional.of(approved));

    // when
    handler.handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, firstReference(approved), PostingOutcome.POSTED));

    // then
    then(publisher).should().publish(null);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldFailARefusedPostingAndAlertAnOperator(CapturedOutput output) {
    // given
    var approved = approvedWriteOff();
    given(writeOffs.getAndLock(approved.publicId())).willReturn(Optional.of(approved));

    // when
    handler.handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, firstReference(approved), PostingOutcome.REFUSED));

    // then
    then(writeOffs).should().save(approved.posted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK).writeOff());
    assertThat(output.getAll()).containsPattern("ERROR .*ledger-service refused a write-off's Posting, it waits for "
      + "an operator's retry publicId=" + approved.publicId() + " reference=" + firstReference(approved));
  }

  @Test
  void shouldCompleteAWriteOffOfADepositNoExchangeHoldsByItsAddress() {
    // given
    var approved = approvedWriteOff(pendingWriteOffOfADepositNoExchangeHolds());
    given(writeOffs.getAndLock(approved.publicId())).willReturn(Optional.of(approved));

    // when
    handler.handle(new WriteOffPosted(null, WRITE_OFF_DEPOSIT_ADDRESS, firstReference(approved),
      PostingOutcome.POSTED));

    // then
    then(writeOffs).should().save(approved.posted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).writeOff());
  }

  @Test
  void shouldCompleteARetriedPostingUnderItsNumber() {
    // given
    var retried = retriedWriteOff();
    given(writeOffs.getAndLock(retried.publicId())).willReturn(Optional.of(retried));

    // when
    handler.handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, retriedReference(retried, 2), PostingOutcome.POSTED));

    // then
    then(writeOffs).should().save(retried.posted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).writeOff());
  }

  @Test
  void shouldIgnoreALateResultForTheReferenceRefusedBefore() {
    // given
    var retried = retriedWriteOff();
    given(writeOffs.getAndLock(retried.publicId())).willReturn(Optional.of(retried));

    // when
    handler.handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, firstReference(retried), PostingOutcome.REFUSED));

    // then
    then(writeOffs).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldWriteNothingForAResultAppliedAgain() {
    // given
    var posted = postedWriteOff();
    given(writeOffs.getAndLock(posted.publicId())).willReturn(Optional.of(posted));

    // when
    handler.handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, firstReference(posted), PostingOutcome.POSTED));

    // then
    then(writeOffs).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRefuseAResultForAWriteOffNoOneHas() {
    // given
    var reference = UUID.randomUUID() + ":WRITE_OFF_POSTING_TRIGGERED";
    given(writeOffs.getAndLock(WriteOff.publicIdOfReference(reference))).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handler.handle(new WriteOffPosted(SOME_EXCHANGE_ID, null, reference,
      PostingOutcome.POSTED)))
      .isInstanceOf(WriteOffNotFoundException.class)
      .hasMessage("No write-off has the reference %s with that subject".formatted(reference));
  }

  @Test
  void shouldRefuseAResultWhoseSubjectIsNotTheWriteOffs() {
    // given
    var approved = approvedWriteOff();
    given(writeOffs.getAndLock(approved.publicId())).willReturn(Optional.of(approved));

    // when / then
    assertThatThrownBy(() -> handler.handle(new WriteOffPosted(UUID.randomUUID(), null, firstReference(approved),
      PostingOutcome.POSTED)))
      .isInstanceOf(WriteOffNotFoundException.class)
      .hasMessage("No write-off has the reference %s with that subject".formatted(firstReference(approved)));
  }
}

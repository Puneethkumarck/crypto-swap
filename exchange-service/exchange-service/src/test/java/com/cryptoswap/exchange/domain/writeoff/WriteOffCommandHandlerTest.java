package com.cryptoswap.exchange.domain.writeoff;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVAL;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVE_KEY;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVE_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.REJECTION;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.REJECT_KEY;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.REJECT_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.RETRY;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.RETRY_KEY;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_ORIGIN;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.approvedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.postedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.recordWriteOffBuilder;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.refusedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.rejectedWriteOff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.WriteOffActionNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.WriteOffNotFoundException;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffAction;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffOrder;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class WriteOffCommandHandlerTest {

  @Mock
  private WriteOffRepository writeOffs;
  @Mock
  private OperatorActionRepository actions;
  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private WriteOffCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new WriteOffCommandHandler(writeOffs, actions, publisher, SOME_ACTION_CLOCK);
  }

  private static OperatorAction actionOn(WriteOff writeOff, OperatorActionType type, String reason, String key,
    com.cryptoswap.exchange.domain.common.model.UserDetails operator) {
    return OperatorAction.keyed(operator, type,
      new OperatorActionSubject(SubjectType.WRITE_OFF, writeOff.publicId().toString()), reason, key,
      SOME_ACTION_CLOCK);
  }

  @Nested
  class Recording {

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveAPendingWriteOffAndAlertAnOperator(CapturedOutput output) {
      // given
      var command = recordWriteOffBuilder().build();
      given(writeOffs.findByOrigin(WRITE_OFF_ORIGIN)).willReturn(Optional.empty());
      given(writeOffs.save(argThat(saved -> saved.getCurrentState() == WriteOff.Status.PENDING)))
        .willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handler.record(command);

      // then
      assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId", "createdAt", "statusHistory")
        .isEqualTo(pendingWriteOff(command));
      assertThat(output.getAll()).containsPattern("ERROR .*Write-off pending an operator's approval publicId="
        + actual.publicId() + " exchangeId=" + actual.exchangeId() + " depositAddress=null amount=0.01 BTC "
        + "creditedAccount=CUSTODY origin=" + WRITE_OFF_ORIGIN);
      then(publisher).shouldHaveNoInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldWriteNothingForAnOriginAlreadyRecorded(CapturedOutput output) {
      // given
      var recorded = pendingWriteOff();
      given(writeOffs.findByOrigin(WRITE_OFF_ORIGIN)).willReturn(Optional.of(recorded));

      // when
      handler.record(recordWriteOffBuilder().build());

      // then
      then(writeOffs).shouldHaveNoMoreInteractions();
      assertThat(output.getAll()).doesNotContain("Write-off pending an operator's approval");
    }

    @Test
    void shouldAnswerTheWriteOffRecordedFirstForItsOrigin() {
      // given
      var recorded = pendingWriteOff();
      given(writeOffs.findByOrigin(WRITE_OFF_ORIGIN)).willReturn(Optional.of(recorded));

      // when
      var actual = handler.record(recordWriteOffBuilder().build());

      // then
      assertThat(actual).isEqualTo(recorded);
    }
  }

  @Nested
  class Approval {

    @Test
    void shouldPostTheLockedWriteOffAndRecordTheKeyedAction() {
      // given
      var pending = pendingWriteOff();
      var change = pending.ordered(APPROVAL, SOME_ACTION_CLOCK);
      given(writeOffs.getAndLock(pending.publicId())).willReturn(Optional.of(pending));
      given(writeOffs.save(change.writeOff())).willReturn(change.writeOff());

      // when
      handler.approve(pending.publicId(), APPROVAL);

      // then
      then(publisher).should().publish(Objects.requireNonNull(change.event()));
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(actionOn(pending,
        OperatorActionType.APPROVE_WRITE_OFF, APPROVE_REASON, APPROVE_KEY, ALICE_USER), "id", "publicId"));
    }

    @Test
    void shouldAnswerTheApprovedWriteOff() {
      // given
      var pending = pendingWriteOff();
      var approved = pending.ordered(APPROVAL, SOME_ACTION_CLOCK).writeOff();
      given(writeOffs.getAndLock(pending.publicId())).willReturn(Optional.of(pending));
      given(writeOffs.save(approved)).willReturn(approved);

      // when
      var actual = handler.approve(pending.publicId(), APPROVAL);

      // then
      assertThat(actual).isEqualTo(approved);
    }

    @Test
    void shouldWriteNothingForAnApprovalReplayed() {
      // given
      var posted = postedWriteOff();
      given(writeOffs.getAndLock(posted.publicId())).willReturn(Optional.of(posted));

      // when
      handler.approve(posted.publicId(), APPROVAL);

      // then
      then(writeOffs).shouldHaveNoMoreInteractions();
      then(publisher).shouldHaveNoInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerAReplayedApprovalWithTheWriteOffAsItStands() {
      // given
      var posted = postedWriteOff();
      given(writeOffs.getAndLock(posted.publicId())).willReturn(Optional.of(posted));

      // when
      var actual = handler.approve(posted.publicId(), APPROVAL);

      // then
      assertThat(actual).isEqualTo(posted);
    }

    @Test
    void shouldRefuseASecondApprovalUnderAnotherKey() {
      // given
      var approved = approvedWriteOff();
      given(writeOffs.getAndLock(approved.publicId())).willReturn(Optional.of(approved));
      var other = new WriteOffOrder("approve-2-again", WriteOffAction.APPROVE, APPROVE_REASON, BOB_USER);

      // when / then
      assertThatThrownBy(() -> handler.approve(approved.publicId(), other))
        .isInstanceOf(WriteOffActionNotOfferedException.class)
        .hasMessage("Write-off %s offers no APPROVE in status POSTING_TRIGGERED".formatted(approved.publicId()));
      then(publisher).shouldHaveNoInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseToApproveARejectedWriteOff() {
      // given
      var rejected = rejectedWriteOff();
      given(writeOffs.getAndLock(rejected.publicId())).willReturn(Optional.of(rejected));

      // when / then
      assertThatThrownBy(() -> handler.approve(rejected.publicId(), APPROVAL))
        .isInstanceOf(WriteOffActionNotOfferedException.class)
        .hasMessage("Write-off %s offers no APPROVE in status REJECTED".formatted(rejected.publicId()));
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAKeyReusedForARejection() {
      // given
      var approved = approvedWriteOff();
      given(writeOffs.getAndLock(approved.publicId())).willReturn(Optional.of(approved));
      var reused = new WriteOffOrder(APPROVE_KEY, WriteOffAction.REJECT, APPROVE_REASON, ALICE_USER);

      // when / then
      assertThatThrownBy(() -> handler.reject(approved.publicId(), reused))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different write-off order".formatted(APPROVE_KEY));
    }

    @Test
    void shouldRefuseAWriteOffNoOneHas() {
      // given
      var publicId = UUID.randomUUID();
      given(writeOffs.getAndLock(publicId)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.approve(publicId, APPROVAL))
        .isInstanceOf(WriteOffNotFoundException.class)
        .hasMessage("No write-off has the ID %s".formatted(publicId));
    }

    @Test
    void shouldRefuseAnOrderOfAnotherActionThanTheRoutes() {
      // given
      var publicId = UUID.randomUUID();

      // when / then
      assertThatThrownBy(() -> handler.approve(publicId, REJECTION))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Expected a APPROVE order, got REJECT");
      then(writeOffs).shouldHaveNoInteractions();
    }
  }

  @Nested
  class Rejection {

    @Test
    void shouldRejectTheLockedWriteOffPublishNothingAndRecordTheKeyedAction() {
      // given
      var pending = pendingWriteOff();
      var rejected = pending.ordered(REJECTION, SOME_ACTION_CLOCK).writeOff();
      given(writeOffs.getAndLock(pending.publicId())).willReturn(Optional.of(pending));
      given(writeOffs.save(rejected)).willReturn(rejected);

      // when
      handler.reject(pending.publicId(), REJECTION);

      // then
      then(publisher).should().publish(null);
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(actionOn(pending,
        OperatorActionType.REJECT_WRITE_OFF, REJECT_REASON, REJECT_KEY, BOB_USER), "id", "publicId"));
    }

    @Test
    void shouldWriteNothingForARejectionReplayed() {
      // given
      var rejected = rejectedWriteOff();
      given(writeOffs.getAndLock(rejected.publicId())).willReturn(Optional.of(rejected));

      // when
      handler.reject(rejected.publicId(), REJECTION);

      // then
      then(writeOffs).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseToRejectAWriteOffAlreadySent() {
      // given
      var refused = refusedWriteOff();
      given(writeOffs.getAndLock(refused.publicId())).willReturn(Optional.of(refused));

      // when / then
      assertThatThrownBy(() -> handler.reject(refused.publicId(), REJECTION))
        .isInstanceOf(WriteOffActionNotOfferedException.class)
        .hasMessage("Write-off %s offers no REJECT in status POSTING_FAILED".formatted(refused.publicId()));
      then(actions).shouldHaveNoInteractions();
    }
  }

  @Nested
  class PostingRetry {

    @Test
    void shouldRetryTheLockedWriteOffPublishTheRequestAndRecordTheKeyedAction() {
      // given
      var refused = refusedWriteOff();
      var change = refused.ordered(RETRY, SOME_ACTION_CLOCK);
      given(writeOffs.getAndLock(refused.publicId())).willReturn(Optional.of(refused));
      given(writeOffs.save(change.writeOff())).willReturn(change.writeOff());

      // when
      handler.retryPosting(refused.publicId(), RETRY);

      // then
      then(publisher).should().publish(Objects.requireNonNull(change.event()));
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(actionOn(refused,
        OperatorActionType.RETRY_WRITE_OFF_POSTING, RETRY_REASON, RETRY_KEY, ALICE_USER), "id", "publicId"));
    }

    @Test
    void shouldRefuseARetryOfAPendingWriteOff() {
      // given
      var pending = pendingWriteOff();
      given(writeOffs.getAndLock(pending.publicId())).willReturn(Optional.of(pending));

      // when / then
      assertThatThrownBy(() -> handler.retryPosting(pending.publicId(), RETRY))
        .isInstanceOf(WriteOffActionNotOfferedException.class)
        .hasMessage("Write-off %s offers no RETRY in status PENDING".formatted(pending.publicId()));
      then(publisher).shouldHaveNoInteractions();
    }
  }
}

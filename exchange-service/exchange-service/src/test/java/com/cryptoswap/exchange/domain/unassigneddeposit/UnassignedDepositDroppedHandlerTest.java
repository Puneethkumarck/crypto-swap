package com.cryptoswap.exchange.domain.unassigneddeposit;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.DEPOSIT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.droppedDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFeePostingFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.unassignedSeenDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositDropped;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.writeoff.WriteOffCommandHandler;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositDroppedHandlerTest {

  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);
  private static final UnassignedDepositDropped DROPPED = new UnassignedDepositDropped(UNASSIGNED_ADDRESS,
    unassignedSeenDeposit(0));

  @Mock
  private UnassignedDepositRepository deposits;
  @Mock
  private EventPublisher<StateChangedEvent> publisher;
  @Mock
  private WriteOffCommandHandler writeOffs;

  private UnassignedDepositDroppedHandler handler;

  @BeforeEach
  void setUp() {
    handler = new UnassignedDepositDroppedHandler(deposits, REQUIRED_CONFIRMATIONS, new UnassignedDepositStateUpdater(),
      publisher, writeOffs, SOME_DEPOSIT_CLOCK);
  }

  @Test
  void shouldDropADepositStillConfirming() {
    // given
    var deposit = confirmingDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(deposit.dropped(SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  @Test
  void shouldKeepADepositDroppedBeforeItWasNotified() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.empty());
    var expected = UnassignedDeposit.createNew(UNASSIGNED_ADDRESS, unassignedSeenDeposit(0), 2, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit().dropped(SOME_DEPOSIT_CLOCK).unassignedDeposit();

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"));
  }

  @Test
  void shouldChangeNothingForADepositAlreadyDropped() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(droppedDeposit()));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).shouldHaveNoMoreInteractions();
  }

  static Stream<UnassignedDeposit> depositsADropDoesNotReverse() {
    return Stream.of(depositPostingTriggered().depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit());
  }

  static Stream<UnassignedDeposit> depositsWhoseReturnWentOut() {
    return Stream.of(returnCompleted(), returnPostingTriggered(), returnPostingFailed());
  }

  @ParameterizedTest
  @MethodSource("depositsWhoseReturnWentOut")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldRecordOneWriteOffForADropAfterTheReturnWentOut(UnassignedDeposit deposit, CapturedOutput output) {
    // given
    var dropped = deposit.droppedAfterConfirmations(SOME_DEPOSIT_CLOCK).unassignedDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit), Optional.of(dropped));
    var expected = new RecordWriteOff(KEY + ":DROPPED", null, UNASSIGNED_ADDRESS, deposit.amount(),
      LedgerAccount.CUSTODY, UnassignedDeposit.DROPPED_AFTER_RETURN);
    given(writeOffs.record(expected)).willReturn(WriteOff.createNew(expected, SOME_DEPOSIT_CLOCK).writeOff());

    // when
    handler.handle(DROPPED);
    handler.handle(DROPPED);

    // then
    then(deposits).should(times(1)).save(dropped);
    then(writeOffs).should(times(1)).record(expected);
    then(publisher).shouldHaveNoInteractions();
    assertThat(output.getAll()).containsPattern("ERROR .*Unassigned deposit dropped after its return was sent; its "
      + "loss waits for an operator's approval publicId=" + deposit.publicId());
  }

  static Stream<UnassignedDeposit> depositsReversedOnceTheirReturnOrFeeSettles() {
    return Stream.of(returnTriggered(), returnFeePostingFailed());
  }

  @ParameterizedTest
  @MethodSource("depositsReversedOnceTheirReturnOrFeeSettles")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldRecordADropWhileAReturnOrFeePostingIsUnderWay(UnassignedDeposit deposit, CapturedOutput output) {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(deposit.droppedAfterConfirmations(SOME_DEPOSIT_CLOCK).unassignedDeposit());
    then(publisher).shouldHaveNoInteractions();
    assertThat(output.getAll()).containsPattern("INFO .*Unassigned deposit dropped while its return or fee Posting "
      + "is under way, it is reversed once that settles publicId=" + deposit.publicId() + " transferId="
      + deposit.transferId() + " status=" + deposit.getCurrentState());
  }

  static Stream<UnassignedDeposit> depositsADropReverses() {
    return Stream.of(depositPostingCompleted(), returnFailed());
  }

  @ParameterizedTest
  @MethodSource("depositsADropDoesNotReverse")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldKeepADropOfARefusedPostingOrAReturnForAnOperator(UnassignedDeposit deposit, CapturedOutput output) {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(deposit.droppedAfterConfirmations(SOME_DEPOSIT_CLOCK).unassignedDeposit());
    then(publisher).shouldHaveNoInteractions();
    assertThat(output.getAll()).containsPattern("ERROR .*Unassigned deposit dropped after its confirmations, it "
      + "cannot be returned and waits for an operator publicId=" + deposit.publicId() + " transferId="
      + deposit.transferId() + " status=" + deposit.getCurrentState());
  }

  @ParameterizedTest
  @MethodSource("depositsADropReverses")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReverseADepositDroppedAfterItsPosting(UnassignedDeposit deposit, CapturedOutput output) {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));
    var expected = new UnassignedDepositStateUpdater().apply(deposit, deposit.dropSteps(SOME_DEPOSIT_CLOCK))
      .getLast().unassignedDeposit();

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(expected);
    then(publisher).should().publish(new UnassignedDepositPostingRequested(deposit.publicId(), UNASSIGNED_ADDRESS,
      KEY + ":DEPOSIT_DROPPED", UnassignedDeposit.DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, DEPOSIT_AMOUNT))));
    assertThat(output.getAll()).containsPattern("INFO .*Unassigned deposit dropped after its Posting, its Posting "
      + "is reversed publicId=" + deposit.publicId() + " transferId=" + deposit.transferId());
  }

  @Test
  void shouldRecordADropWhileThePostingIsInFlight() {
    // given
    var deposit = depositPostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(deposit.droppedAfterConfirmations(SOME_DEPOSIT_CLOCK).unassignedDeposit());
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldChangeNothingForADropAlreadyKept() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(dropPostingTriggered()));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).shouldHaveNoMoreInteractions();
  }

}

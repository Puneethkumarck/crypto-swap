package com.cryptoswap.exchange.domain.unassigneddeposit;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.DEPOSIT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_ORDER_AGAIN;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.droppedWhilePostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFeePostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositPostedHandlerTest {

  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);
  private static final String DEPOSIT_REFERENCE = KEY + ":DEPOSIT_POSTING_TRIGGERED";
  private static final String RETURN_REFERENCE = KEY + ":RETURN_POSTING_TRIGGERED:1";
  private static final String DROP_REFERENCE = KEY + ":DEPOSIT_DROPPED";
  private static final String FEE_REFERENCE = KEY + ":RETURN_FEE_POSTING_TRIGGERED:1";

  @Mock
  private UnassignedDepositRepository deposits;
  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private UnassignedDepositPostedHandler handler;

  @BeforeEach
  void setUp() {
    handler = new UnassignedDepositPostedHandler(deposits, new UnassignedDepositStateUpdater(), publisher,
      SOME_DEPOSIT_CLOCK);
  }

  @Test
  void shouldCompleteTheDepositsPosting() {
    // given
    var deposit = depositPostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.POSTED));

    // then
    then(deposits).should().save(deposit.depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  @Test
  void shouldCompleteTheReturnsPosting() {
    // given
    var deposit = returnPostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, RETURN_REFERENCE, PostingOutcome.POSTED));

    // then
    then(deposits).should().save(deposit.returnPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldFailARefusedPostingAndAlertAnOperator(CapturedOutput output) {
    // given
    var deposit = depositPostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.REFUSED));

    // then
    then(deposits).should().save(deposit.depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit());
    assertThat(output.getAll()).containsPattern("ERROR .*ledger-service refused an unassigned deposit's Posting, it "
      + "waits for an operator publicId=" + deposit.publicId() + " reference=" + DEPOSIT_REFERENCE);
  }

  @Test
  void shouldIgnoreAResultTheDepositNoLongerWaitsOn() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(depositPostingCompleted()));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.POSTED));

    // then
    then(deposits).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldIgnoreARefusalOfTheEarlierReferenceAfterARetry() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(depositPostingRetried()));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.REFUSED));

    // then
    then(deposits).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldReverseADepositDroppedWhileItsFeePostingWasInFlight() {
    // given
    var triggered = returnFeePostingTriggered();
    var deposit = new UnassignedDepositStateUpdater().apply(triggered, triggered.dropSteps(SOME_DEPOSIT_CLOCK))
      .getLast().unassignedDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));
    var expected = new UnassignedDepositStateUpdater().apply(deposit,
      deposit.postedSteps(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK)).getLast().unassignedDeposit();

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, FEE_REFERENCE, PostingOutcome.POSTED));

    // then
    then(deposits).should().save(expected);
    then(publisher).should().publish(new UnassignedDepositPostingRequested(deposit.publicId(), UNASSIGNED_ADDRESS,
      DROP_REFERENCE, UnassignedDeposit.DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, DEPOSIT_AMOUNT))));
  }

  @Test
  void shouldIgnoreARefusalOfTheEarlierDropReferenceAfterARetry() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(dropPostingRetried()));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DROP_REFERENCE, PostingOutcome.REFUSED));

    // then
    then(deposits).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldCompleteARetriedDropPosting() {
    // given
    var deposit = dropPostingRetried();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DROP_REFERENCE + ":2", PostingOutcome.POSTED));

    // then
    then(deposits).should().save(deposit.dropPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  @Test
  void shouldCompleteARetriedDepositPosting() {
    // given
    var deposit = depositPostingRetried();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE + ":2", PostingOutcome.POSTED));

    // then
    then(deposits).should().save(deposit.depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  @Test
  void shouldFailARetriedReturnPostingRefusedAgain() {
    // given
    var deposit = returnPostingRetried();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, RETURN_REFERENCE + ":2", PostingOutcome.REFUSED));

    // then
    then(deposits).should().save(deposit.returnPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit());
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldAlertAnOperatorOfARetriedPostingRefusedAgain(CapturedOutput output) {
    // given
    var deposit = depositPostingRetried();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE + ":2", PostingOutcome.REFUSED));

    // then
    assertThat(output.getAll()).containsPattern("ERROR .*ledger-service refused an unassigned deposit's Posting, it "
      + "waits for an operator publicId=" + deposit.publicId() + " reference=" + DEPOSIT_REFERENCE + ":2");
  }

  @Test
  void shouldIgnoreARefusalOfTheReturnPostingsEarlierReferenceAfterARetry() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(returnPostingRetried()));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, RETURN_REFERENCE, PostingOutcome.REFUSED));

    // then
    then(deposits).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldIgnoreAPostingResultNamingTheReturnsTransfer() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(returnTriggered()));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, KEY + ":RETURN_TRIGGERED:1", PostingOutcome.POSTED));

    // then
    then(deposits).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldReverseADepositDroppedWhileItsPostingWasInFlight() {
    // given
    var deposit = droppedWhilePostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));
    var expected = new UnassignedDepositStateUpdater().apply(deposit,
      deposit.postedSteps(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK)).getLast().unassignedDeposit();

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.POSTED));

    // then
    then(deposits).should().save(expected);
    then(publisher).should().publish(new UnassignedDepositPostingRequested(deposit.publicId(), UNASSIGNED_ADDRESS,
      DROP_REFERENCE, UnassignedDeposit.DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, DEPOSIT_AMOUNT))));
  }

  @Test
  void shouldNotReverseADroppedDepositWhosePostingWasRefused() {
    // given
    var deposit = droppedWhilePostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.REFUSED));

    // then
    then(deposits).should().save(deposit.depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit());
    then(publisher).shouldHaveNoInteractions();
  }

  @ParameterizedTest
  @EnumSource(PostingOutcome.class)
  void shouldEndTheMirrorPosting(PostingOutcome outcome) {
    // given
    var deposit = dropPostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DROP_REFERENCE, outcome));

    // then
    then(deposits).should().save(deposit.dropPosted(outcome, SOME_DEPOSIT_CLOCK).unassignedDeposit());
    then(publisher).shouldHaveNoInteractions();
  }

  @ParameterizedTest
  @EnumSource(PostingOutcome.class)
  void shouldEndTheFeePostingOfAFailedReturn(PostingOutcome outcome) {
    // given
    var deposit = returnFeePostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, FEE_REFERENCE, outcome));

    // then
    then(deposits).should().save(deposit.returnFeePosted(outcome, SOME_DEPOSIT_CLOCK).unassignedDeposit());
    then(publisher).shouldHaveNoInteractions();
  }

  static Stream<Arguments> postingsWaitedOn() {
    return Stream.of(Arguments.of(dropPostingTriggered(), DROP_REFERENCE),
      Arguments.of(returnFeePostingTriggered(), FEE_REFERENCE));
  }

  @ParameterizedTest
  @MethodSource("postingsWaitedOn")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldAlertAnOperatorOfARefusedMirrorOrFeePosting(UnassignedDeposit deposit, String reference,
    CapturedOutput output) {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, reference, PostingOutcome.REFUSED));

    // then
    assertThat(output.getAll()).containsPattern("ERROR .*ledger-service refused an unassigned deposit's Posting, it "
      + "waits for an operator publicId=" + deposit.publicId() + " reference=" + reference);
  }

  @Test
  void shouldIgnoreTheFeePostingOfAnEarlierAttempt() {
    // given
    var retried = returnFeePostingTriggered().returnFeePosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit().returnRequested(SOME_RETURN_ORDER_AGAIN, FEE_ESTIMATE, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(retried));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, FEE_REFERENCE, PostingOutcome.REFUSED));

    // then
    then(deposits).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAReferenceNoDepositHas() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.empty());
    var posted = new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.POSTED);

    // when / then
    assertThatThrownBy(() -> handler.handle(posted))
      .isInstanceOf(UnassignedDepositNotFoundException.class)
      .hasMessage("No unassigned deposit has the reference " + DEPOSIT_REFERENCE);
  }

  @Test
  void shouldRefuseAResultForAnotherDepositAddress() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(depositPostingTriggered()));
    var posted = new UnassignedDepositPosted("bc1qanother", DEPOSIT_REFERENCE, PostingOutcome.POSTED);

    // when / then
    assertThatThrownBy(() -> handler.handle(posted)).isInstanceOf(UnassignedDepositNotFoundException.class);
  }
}

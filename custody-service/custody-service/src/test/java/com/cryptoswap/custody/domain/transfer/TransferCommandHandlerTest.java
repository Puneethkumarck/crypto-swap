package com.cryptoswap.custody.domain.transfer;

import static com.cryptoswap.custody.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_DURATION;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.REQUEST_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_CHAIN_FAILURE;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_CLAIM;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_CONFIRMED;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SENT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.acceptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.attemptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedOnChainTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.exceptions.DepositReturnedException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.exceptions.TransferNotFoundException;
import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.model.TransferChangeResult;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import java.time.Clock;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class TransferCommandHandlerTest {

  @Mock
  private TransferRepository repository;

  @Mock
  private EventPublisher<TransferSettled> publisher;

  private TransferCommandHandler handlerAt(Clock clock) {
    return new TransferCommandHandler(repository, publisher, SOME_CLAIM, clock);
  }

  @Test
  void shouldRecordANewRequestClaimedForThisDelivery() {
    // given
    var expected = newTransfer(SWEEP_REQUEST);
    given(repository.findByReference(SWEEP_REQUEST.idempotencyReference())).willReturn(Optional.empty());
    given(repository.save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId")))
      .willAnswer(invocation -> invocation.getArgument(0));

    // when
    handlerAt(REQUEST_CLOCK).record(SWEEP_REQUEST);

    // then
    then(repository).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"));
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldResumeATransferInFlightWhoseClaimEnded() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var claimed = inFlight.claim(CLAIM_ENDED_CLOCK, CLAIM_DURATION).transfer();
    given(repository.findByReference(SWEEP_REQUEST.idempotencyReference())).willReturn(Optional.of(inFlight));
    given(repository.save(claimed)).willReturn(claimed);

    // when
    var actual = handlerAt(CLAIM_ENDED_CLOCK).record(SWEEP_REQUEST);

    // then
    assertThat(actual).isEqualTo(claimed);
  }

  @Test
  void shouldLeaveASettledTransferAsItIs() {
    // given
    var settled = completedTransfer(SWEEP_REQUEST);
    given(repository.findByReference(SWEEP_REQUEST.idempotencyReference())).willReturn(Optional.of(settled));

    // when
    var actual = handlerAt(SETTLE_CLOCK).record(SWEEP_REQUEST);

    // then
    assertThat(actual).isEqualTo(settled);
  }

  @Test
  void shouldRefuseATransferAnotherDeliveryHolds() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    given(repository.findByReference(SWEEP_REQUEST.idempotencyReference())).willReturn(Optional.of(inFlight));

    // when / then
    assertThatThrownBy(() -> handlerAt(SETTLE_CLOCK).record(SWEEP_REQUEST))
      .isInstanceOf(TransferRaceException.class)
      .hasMessage("Transfer sweep-6f1c1b0e is being sent by another delivery");
  }

  @Test
  void shouldRefuseAReferenceReusedForAnotherTransfer() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var other = requestTransferBuilder().purpose(TransferPurpose.REFUND).build();
    given(repository.findByReference(SWEEP_REQUEST.idempotencyReference())).willReturn(Optional.of(inFlight));

    // when / then
    assertThatThrownBy(() -> handlerAt(SETTLE_CLOCK).record(other))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("Transfer reference sweep-6f1c1b0e was already used for another transfer");
  }

  @Test
  void shouldAcceptTheSendWithoutPublishingAResult() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var accepted = inFlight.report(SOME_SENT, SETTLE_CLOCK).transfer();
    given(repository.findByPublicId(inFlight.publicId())).willReturn(Optional.of(inFlight));
    given(repository.save(accepted)).willReturn(accepted);

    // when
    handlerAt(SETTLE_CLOCK).accept(inFlight, SOME_SENT);

    // then
    then(repository).should().save(accepted);
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldCompleteASendTheVendorReportsConfirmedAndPublishItsResult() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var result = inFlight.report(SOME_CONFIRMED, SETTLE_CLOCK);
    given(repository.findByPublicId(inFlight.publicId())).willReturn(Optional.of(inFlight));
    given(repository.save(result.transfer())).willReturn(result.transfer());

    // when
    handlerAt(SETTLE_CLOCK).accept(inFlight, SOME_CONFIRMED);

    // then
    then(repository).should().save(result.transfer());
    then(publisher).should().publish((TransferSettled) result.event());
  }

  @Test
  void shouldLeaveATransferAWebhookAlreadyAccepted() {
    // given
    var held = newTransfer(SWEEP_REQUEST);
    var accepted = held.report(SOME_SENT, SETTLE_CLOCK).transfer();
    given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(accepted));

    // when
    handlerAt(SETTLE_CLOCK).accept(held, SOME_SENT);

    // then
    then(repository).should().findByPublicId(held.publicId());
    then(repository).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldPublishAConfirmedSendWithoutAFeeAndWarnOfIt(CapturedOutput output) {
    // given
    var accepted = acceptedTransfer(SWEEP_REQUEST);
    var withoutFee = new SentTransfer(SOME_SENT.vendorTransferId(), SOME_SENT.transactionHash(), VENUE_ADDRESS, null,
      true);
    var result = accepted.report(withoutFee, CONFIRM_CLOCK);
    given(repository.findByPublicId(accepted.publicId())).willReturn(Optional.of(accepted));
    given(repository.save(result.transfer())).willReturn(result.transfer());

    // when
    handlerAt(CONFIRM_CLOCK).report(accepted.publicId(), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      new VendorSend.Sent(withoutFee));

    // then
    then(publisher).should().publish((TransferSettled) result.event());
    assertThat(output.getAll()).containsPattern("WARN .*Transfer confirmed without a network fee from the vendor "
      + "transferId=" + accepted.publicId());
  }

  @Test
  void shouldFailTheTransferAndPublishItsResult() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var result = inFlight.fail(SOME_REFUSAL, SETTLE_CLOCK);
    given(repository.findByPublicId(inFlight.publicId())).willReturn(Optional.of(inFlight));
    given(repository.save(result.transfer())).willReturn(result.transfer());

    // when
    handlerAt(SETTLE_CLOCK).fail(inFlight, SOME_REFUSAL);

    // then
    then(repository).should().save(result.transfer());
    then(publisher).should().publish((TransferSettled) result.event());
  }

  @Test
  void shouldNotSettleATransferTwice() {
    // given
    var held = newTransfer(SWEEP_REQUEST);
    var settled = held.report(SOME_CONFIRMED, SETTLE_CLOCK).transfer();
    given(repository.findByPublicId(settled.publicId())).willReturn(Optional.of(settled));

    // when
    handlerAt(SETTLE_CLOCK).fail(held, SOME_REFUSAL);

    // then
    then(repository).should().findByPublicId(settled.publicId());
    then(repository).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseToSettleAnUnknownTransfer() {
    // given
    var unknown = newTransfer(SWEEP_REQUEST);
    given(repository.findByPublicId(unknown.publicId())).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handlerAt(SETTLE_CLOCK).accept(unknown, SOME_SENT))
      .isInstanceOf(TransferNotFoundException.class)
      .hasMessage("No transfer %s is recorded".formatted(unknown.publicId()));
  }

  @Test
  void shouldRefuseAReportOfAnUnknownTransfer() {
    // given
    var unknown = newTransfer(SWEEP_REQUEST);
    given(repository.findByPublicId(unknown.publicId())).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handlerAt(SETTLE_CLOCK).report(unknown.publicId(), SOME_VENDOR_TRANSFER_ID,
      SOME_SEND_HASH, new VendorSend.Sent(SOME_CONFIRMED)))
      .isInstanceOf(TransferNotFoundException.class)
      .hasMessage("No transfer %s is recorded".formatted(unknown.publicId()));
  }

  // A webhook settles the transfer as it is now, and saves under its version.
  @ParameterizedTest
  @MethodSource("changingReports")
  void shouldRecordWhatTheVendorReportsAboutTheSend(Transfer current, VendorSend report,
    TransferChangeResult expected) {
    // given
    given(repository.findByPublicId(current.publicId())).willReturn(Optional.of(current));
    given(repository.save(expected.transfer())).willReturn(expected.transfer());

    // when
    handlerAt(CONFIRM_CLOCK).report(current.publicId(), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, report);

    // then
    then(repository).should().save(expected.transfer());
    if (expected.event() instanceof TransferSettled settled) {
      then(publisher).should().publish(settled);
    } else {
      then(publisher).shouldHaveNoInteractions();
    }
  }

  private static Stream<Arguments> changingReports() {
    var inFlight = attemptedTransfer(SWEEP_REQUEST);
    var accepted = acceptedTransfer(SWEEP_REQUEST);
    var replacement = new SentTransfer(OTHER_TRANSFER_ID, OTHER_TX_HASH, VENUE_ADDRESS, null, false);
    return Stream.of(
      Arguments.of(inFlight, new VendorSend.Sent(SOME_SENT), inFlight.report(SOME_SENT, CONFIRM_CLOCK)),
      Arguments.of(inFlight, new VendorSend.Sent(SOME_CONFIRMED), inFlight.report(SOME_CONFIRMED, CONFIRM_CLOCK)),
      Arguments.of(inFlight, new VendorSend.MovedNoCoins(SOME_CHAIN_FAILURE),
        inFlight.fail(SOME_CHAIN_FAILURE, CONFIRM_CLOCK)),
      Arguments.of(accepted, new VendorSend.Sent(SOME_CONFIRMED), accepted.report(SOME_CONFIRMED, CONFIRM_CLOCK)),
      Arguments.of(accepted, new VendorSend.Sent(replacement), accepted.report(replacement, CONFIRM_CLOCK)),
      Arguments.of(accepted, new VendorSend.MovedNoCoins(SOME_CHAIN_FAILURE),
        accepted.failOnChain(SOME_CHAIN_FAILURE, CONFIRM_CLOCK)));
  }

  @ParameterizedTest
  @MethodSource("reportsThatChangeNothing")
  void shouldChangeNothingForAReportThatAddsNothing(Transfer current, VendorSend report) {
    // given
    given(repository.findByPublicId(current.publicId())).willReturn(Optional.of(current));

    // when
    handlerAt(CONFIRM_CLOCK).report(current.publicId(), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, report);

    // then
    then(repository).should().findByPublicId(current.publicId());
    then(repository).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  private static Stream<Arguments> reportsThatChangeNothing() {
    var accepted = acceptedTransfer(SWEEP_REQUEST);
    var completed = completedTransfer(SWEEP_REQUEST);
    var failed = failedOnChainTransfer(SWEEP_REQUEST);
    var unresolved = new VendorSend.ReplacedUnresolved("BitGo reports the send replaced, and it cannot be read");
    return Stream.of(
      Arguments.of(accepted, new VendorSend.Sent(SOME_SENT)),
      Arguments.of(accepted, unresolved),
      Arguments.of(completed, new VendorSend.Sent(SOME_CONFIRMED)),
      Arguments.of(completed, new VendorSend.MovedNoCoins("The custody vendor reports the send as removed")),
      Arguments.of(completed, unresolved),
      Arguments.of(failed, new VendorSend.MovedNoCoins(SOME_CHAIN_FAILURE)),
      Arguments.of(failed, new VendorSend.Sent(SOME_CONFIRMED)),
      Arguments.of(accepted, new VendorSend.Refused(SOME_REFUSAL)),
      Arguments.of(accepted, new VendorSend.RefusedUnderItsKey(SOME_REFUSAL)),
      Arguments.of(accepted, new VendorSend.AwaitingApproval("approval-1")));
  }

  // A send that moved no coins settles the transfer, and an operator is alerted.
  @ParameterizedTest
  @MethodSource("deadSendsAnOperatorMustSee")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldFailAndLogAtErrorASendThatMovedNoCoins(Transfer current, TransferChangeResult expected, String logged,
    CapturedOutput output) {
    // given
    given(repository.findByPublicId(current.publicId())).willReturn(Optional.of(current));
    given(repository.save(expected.transfer())).willReturn(expected.transfer());

    // when
    handlerAt(CONFIRM_CLOCK).report(current.publicId(), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      new VendorSend.MovedNoCoins(SOME_CHAIN_FAILURE));

    // then
    then(repository).should().save(expected.transfer());
    then(publisher).should().publish((TransferSettled) expected.event());
    assertThat(output.getAll()).containsPattern("ERROR .*" + logged + ".*transferId=" + current.publicId());
  }

  private static Stream<Arguments> deadSendsAnOperatorMustSee() {
    var accepted = acceptedTransfer(SWEEP_REQUEST);
    var inFlight = attemptedTransfer(SWEEP_REQUEST);
    return Stream.of(
      Arguments.of(accepted, accepted.failOnChain(SOME_CHAIN_FAILURE, CONFIRM_CLOCK),
        "Transfer accepted by the vendor failed on chain"),
      Arguments.of(inFlight, inFlight.fail(SOME_CHAIN_FAILURE, CONFIRM_CLOCK),
        "Transfer sent by the vendor moved no coins"));
  }

  // A report that changes nothing, but that an operator must see.
  @ParameterizedTest
  @MethodSource("reportsAnOperatorMustSee")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldLogAtErrorAReportAnOperatorMustSee(Transfer current, String sendId, String sendHash, VendorSend report,
    String logged, CapturedOutput output) {
    // given
    given(repository.findByPublicId(current.publicId())).willReturn(Optional.of(current));

    // when
    handlerAt(CONFIRM_CLOCK).report(current.publicId(), sendId, sendHash, report);

    // then
    then(repository).should().findByPublicId(current.publicId());
    then(repository).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
    assertThat(output.getAll()).containsPattern("ERROR .*" + logged + ".*transferId=" + current.publicId());
  }

  private static Stream<Arguments> reportsAnOperatorMustSee() {
    var accepted = acceptedTransfer(SWEEP_REQUEST);
    var completed = completedTransfer(SWEEP_REQUEST);
    var unresolved = new VendorSend.ReplacedUnresolved("BitGo reports the send replaced, and it cannot be read");
    var dead = new VendorSend.MovedNoCoins(SOME_CHAIN_FAILURE);
    return Stream.of(
      Arguments.of(completed, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        new VendorSend.MovedNoCoins("The custody vendor reports the send as removed"),
        "Transfer undone on chain after its completed result was published"),
      Arguments.of(accepted, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, unresolved,
        "Transfer send replaced by a transfer that cannot be read"),
      Arguments.of(failedTransfer(SWEEP_REQUEST), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        new VendorSend.Sent(SOME_CONFIRMED), "Transfer sent by the vendor after its failed result was published"),
      // The transfer records the send that replaced the dead one, which may still confirm.
      Arguments.of(accepted, OTHER_TRANSFER_ID, OTHER_TX_HASH, dead,
        "Transfer reported moved no coins under a send it no longer records; it is left as it is for an operator"),
      Arguments.of(accepted, OTHER_TRANSFER_ID, null, dead,
        "Transfer reported moved no coins under a send it no longer records; it is left as it is for an operator"));
  }

  // A failed result is published already: an unreadable replacement of its send changes nothing
  // and pages no operator.
  @ParameterizedTest
  @MethodSource("failedTransfers")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldIgnoreAnUnreadableReplacementOfAFailedTransfer(Transfer current, CapturedOutput output) {
    // given
    given(repository.findByPublicId(current.publicId())).willReturn(Optional.of(current));

    // when
    handlerAt(CONFIRM_CLOCK).report(current.publicId(), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      new VendorSend.ReplacedUnresolved("BitGo reports the send replaced, and it cannot be read"));

    // then
    then(repository).should().findByPublicId(current.publicId());
    then(repository).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
    assertThat(output.getAll()).doesNotContain("ERROR")
      .containsPattern("INFO .*Transfer already failed.*transferId=" + current.publicId());
  }

  private static Stream<Transfer> failedTransfers() {
    return Stream.of(failedTransfer(SWEEP_REQUEST), failedOnChainTransfer(SWEEP_REQUEST));
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldRecordAndAlertAnOverdueSend(CapturedOutput output) {
    // given
    var accepted = acceptedTransfer(SWEEP_REQUEST);
    var alerted = accepted.markOverdueAlerted(CONFIRM_CLOCK).transfer();
    given(repository.findByPublicId(accepted.publicId())).willReturn(Optional.of(accepted));
    given(repository.save(alerted)).willReturn(alerted);

    // when
    var actual = handlerAt(CONFIRM_CLOCK).alertOverdue(accepted.publicId());

    // then
    assertThat(actual).isTrue();
    then(repository).should().save(alerted);
    then(publisher).shouldHaveNoInteractions();
    assertThat(output.getAll()).containsPattern("ERROR .*Transfer accepted by the vendor has not confirmed on chain "
      + "in time.*transferId=" + accepted.publicId());
  }

  // The page the job read is older than this transaction: a webhook may have settled the transfer,
  // or another run alerted on it, since.
  @ParameterizedTest
  @MethodSource("transfersNoLongerOverdue")
  @ExtendWith(OutputCaptureExtension.class)
  void shouldNotAlertATransferNoLongerOverdue(Transfer current, CapturedOutput output) {
    // given
    given(repository.findByPublicId(current.publicId())).willReturn(Optional.of(current));

    // when
    var actual = handlerAt(CONFIRM_CLOCK).alertOverdue(current.publicId());

    // then
    assertThat(actual).isFalse();
    then(repository).should().findByPublicId(current.publicId());
    then(repository).shouldHaveNoMoreInteractions();
    assertThat(output.getAll()).doesNotContain("ERROR");
  }

  private static Stream<Transfer> transfersNoLongerOverdue() {
    return Stream.of(completedTransfer(SWEEP_REQUEST), failedOnChainTransfer(SWEEP_REQUEST),
      acceptedTransfer(SWEEP_REQUEST).markOverdueAlerted(CONFIRM_CLOCK).transfer());
  }

  @Test
  void shouldCountAFailedOverdueAlert() {
    // given
    var accepted = acceptedTransfer(SWEEP_REQUEST);
    var counted = accepted.countFailedOverdueAlert().transfer();
    given(repository.findByPublicId(accepted.publicId())).willReturn(Optional.of(accepted));
    given(repository.save(counted)).willReturn(counted);

    // when
    handlerAt(CONFIRM_CLOCK).countFailedOverdueAlert(accepted.publicId(), 5);

    // then
    then(repository).should().save(counted);
    then(publisher).shouldHaveNoInteractions();
  }

  // At max-attempts the job stops alerting on the transfer; it stays in flight, and this ERROR is
  // the operator's alert.
  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldGiveUpAnOverdueAlertAtMaxAttemptsAndLogItAtError(CapturedOutput output) {
    // given
    var accepted = acceptedTransfer(SWEEP_REQUEST).countFailedOverdueAlert().transfer();
    var counted = accepted.countFailedOverdueAlert().transfer();
    given(repository.findByPublicId(accepted.publicId())).willReturn(Optional.of(accepted));
    given(repository.save(counted)).willReturn(counted);

    // when
    handlerAt(CONFIRM_CLOCK).countFailedOverdueAlert(accepted.publicId(), 2);

    // then
    then(repository).should().save(counted);
    assertThat(output.getAll()).containsPattern("ERROR .*Transfer accepted by the vendor has not confirmed on chain "
      + "in time, and its alert could not be recorded; the job alerts on it no more.*transferId="
      + accepted.publicId());
  }

  @Test
  void shouldNotCountAFailedOverdueAlertOfATransferNoLongerAccepted() {
    // given
    var completed = completedTransfer(SWEEP_REQUEST);
    given(repository.findByPublicId(completed.publicId())).willReturn(Optional.of(completed));

    // when
    handlerAt(CONFIRM_CLOCK).countFailedOverdueAlert(completed.publicId(), 5);

    // then
    then(repository).should().findByPublicId(completed.publicId());
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldHoldTheDepositOfAReturnInFlight() {
    // given
    var inFlight = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS));
    var held = inFlight.holdDeposit().transfer();
    given(repository.save(held)).willReturn(held);

    // when
    var actual = handlerAt(SETTLE_CLOCK).holdDeposit(inFlight);

    // then
    assertThat(actual).isEqualTo(held);
  }

  @Test
  void shouldLetTheRefusalOfASecondHoldThrough() {
    // given
    var inFlight = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS));
    var refusal = DepositReturnedException.of(SOME_TRANSFER_ID, SOME_ETH_ADDRESS, new IllegalStateException());
    given(repository.save(inFlight.holdDeposit().transfer())).willThrow(refusal);

    // when / then
    assertThatThrownBy(() -> handlerAt(SETTLE_CLOCK).holdDeposit(inFlight))
      .isSameAs(refusal);
  }

  @Test
  void shouldRecordTheSendAttemptAndClaimTheTransferForTheSend() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var attempted = inFlight.recordSendAttempt(SETTLE_CLOCK, CLAIM_DURATION).transfer();
    given(repository.save(attempted)).willReturn(attempted);

    // when
    var actual = handlerAt(SETTLE_CLOCK).recordSendAttempt(inFlight);

    // then
    assertThat(actual).isEqualTo(attempted);
  }

  @Test
  void shouldGiveUpTheClaimOfATransferInFlight() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var unclaimed = inFlight.unclaim().transfer();
    given(repository.findByPublicId(inFlight.publicId())).willReturn(Optional.of(inFlight));
    given(repository.save(unclaimed)).willReturn(unclaimed);

    // when
    handlerAt(SETTLE_CLOCK).unclaim(inFlight, false);

    // then
    then(repository).should().save(unclaimed);
  }

  @Test
  void shouldGiveUpTheClaimAndForgetASendTheVendorDidNotTake() {
    // given
    var attempted = attemptedTransfer(SWEEP_REQUEST);
    var released = attempted.unclaim().transfer().forgetSendAttempt().transfer();
    given(repository.findByPublicId(attempted.publicId())).willReturn(Optional.of(attempted));
    given(repository.save(released)).willReturn(released);

    // when
    handlerAt(SETTLE_CLOCK).unclaim(attempted, true);

    // then
    then(repository).should().save(released);
  }

  @Test
  void shouldRecordThatTheVendorHoldsTheSendForAnApproval() {
    // given
    var attempted = attemptedTransfer(SWEEP_REQUEST);
    var awaiting = attempted.recordAwaitingApproval("approval-1").transfer();
    given(repository.save(awaiting)).willReturn(awaiting);

    // when
    var actual = handlerAt(SETTLE_CLOCK).recordAwaitingApproval(attempted, "approval-1");

    // then
    assertThat(actual).isEqualTo(awaiting);
  }

  // The coins left custody after the failed result was published, which only an operator can put right.
  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldLogAtErrorASendAcceptedForATransferAlreadyFailed(CapturedOutput output) {
    // given
    var held = newTransfer(SWEEP_REQUEST);
    var failed = held.fail(SOME_REFUSAL, SETTLE_CLOCK).transfer();
    given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(failed));

    // when
    handlerAt(SETTLE_CLOCK).accept(held, SOME_SENT);

    // then
    then(repository).should().findByPublicId(held.publicId());
    then(repository).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
    assertThat(output.getAll()).containsPattern("ERROR .*Transfer sent by the vendor after its failed result was "
      + "published transferId=" + held.publicId());
  }

  @Test
  void shouldNotGiveUpAClaimAnotherDeliveryTookSince() {
    // given
    var held = newTransfer(SWEEP_REQUEST);
    var takenSince = held.claim(CLAIM_ENDED_CLOCK, CLAIM_DURATION).transfer();
    given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(takenSince));

    // when
    handlerAt(CLAIM_ENDED_CLOCK).unclaim(held, true);

    // then
    then(repository).should().findByPublicId(held.publicId());
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldNotUnclaimASettledTransfer() {
    // given
    Transfer settled = completedTransfer(SWEEP_REQUEST);
    given(repository.findByPublicId(settled.publicId())).willReturn(Optional.of(settled));

    // when
    handlerAt(SETTLE_CLOCK).unclaim(settled, false);

    // then
    then(repository).should().findByPublicId(settled.publicId());
    then(repository).shouldHaveNoMoreInteractions();
  }
}

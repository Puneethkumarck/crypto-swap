package com.cryptoswap.custody.domain.transfer;

import static com.cryptoswap.custody.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_DURATION;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.REQUEST_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_CLAIM;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SENT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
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
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
  void shouldCompleteTheTransferAndPublishItsResult() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var result = inFlight.complete(SOME_SENT, SETTLE_CLOCK);
    given(repository.findByPublicId(inFlight.publicId())).willReturn(Optional.of(inFlight));
    given(repository.save(result.transfer())).willReturn(result.transfer());

    // when
    handlerAt(SETTLE_CLOCK).complete(inFlight.publicId(), SOME_SENT);

    // then
    then(repository).should().save(result.transfer());
    then(publisher).should().publish((TransferSettled) result.event());
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldPublishASendWithoutAFeeAndWarnOfIt(CapturedOutput output) {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var withoutFee = new SentTransfer(SOME_SENT.vendorTransferId(), SOME_SENT.transactionHash(), VENUE_ADDRESS, null);
    var result = inFlight.complete(withoutFee, SETTLE_CLOCK);
    given(repository.findByPublicId(inFlight.publicId())).willReturn(Optional.of(inFlight));
    given(repository.save(result.transfer())).willReturn(result.transfer());

    // when
    handlerAt(SETTLE_CLOCK).complete(inFlight.publicId(), withoutFee);

    // then
    then(publisher).should().publish((TransferSettled) result.event());
    assertThat(output.getAll()).containsPattern("WARN .*Transfer sent without a network fee from the vendor "
      + "transferId=" + inFlight.publicId());
  }

  @Test
  void shouldFailTheTransferAndPublishItsResult() {
    // given
    var inFlight = newTransfer(SWEEP_REQUEST);
    var result = inFlight.fail(SOME_REFUSAL, SETTLE_CLOCK);
    given(repository.findByPublicId(inFlight.publicId())).willReturn(Optional.of(inFlight));
    given(repository.save(result.transfer())).willReturn(result.transfer());

    // when
    handlerAt(SETTLE_CLOCK).fail(inFlight.publicId(), SOME_REFUSAL);

    // then
    then(repository).should().save(result.transfer());
    then(publisher).should().publish((TransferSettled) result.event());
  }

  @Test
  void shouldNotSettleATransferTwice() {
    // given
    var settled = completedTransfer(SWEEP_REQUEST);
    given(repository.findByPublicId(settled.publicId())).willReturn(Optional.of(settled));

    // when
    handlerAt(SETTLE_CLOCK).fail(settled.publicId(), SOME_REFUSAL);

    // then
    then(repository).should().findByPublicId(settled.publicId());
    then(repository).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseToSettleAnUnknownTransfer() {
    // given
    var unknown = newTransfer(SWEEP_REQUEST).publicId();
    given(repository.findByPublicId(unknown)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handlerAt(SETTLE_CLOCK).complete(unknown, SOME_SENT))
      .isInstanceOf(TransferNotFoundException.class)
      .hasMessage("No transfer %s is recorded".formatted(unknown));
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
    handlerAt(SETTLE_CLOCK).unclaim(inFlight);

    // then
    then(repository).should().save(unclaimed);
  }

  @Test
  void shouldNotGiveUpAClaimAnotherDeliveryTookSince() {
    // given
    var held = newTransfer(SWEEP_REQUEST);
    var takenSince = held.claim(CLAIM_ENDED_CLOCK, CLAIM_DURATION).transfer();
    given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(takenSince));

    // when
    handlerAt(CLAIM_ENDED_CLOCK).unclaim(held);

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
    handlerAt(SETTLE_CLOCK).unclaim(settled);

    // then
    then(repository).should().findByPublicId(settled.publicId());
    then(repository).shouldHaveNoMoreInteractions();
  }
}

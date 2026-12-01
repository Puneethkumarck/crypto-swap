package com.cryptoswap.custody.domain.transfer.model.core;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_DURATION;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_ENDED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.REQUESTED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.REQUEST_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SENT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.attemptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.common.model.UserDetails;
import com.cryptoswap.custody.domain.exceptions.TransferPurposeException;
import com.cryptoswap.custody.domain.exceptions.TransferRuleViolationException;
import com.cryptoswap.custody.domain.exceptions.TransferStateMachineException;
import com.cryptoswap.custody.domain.statemachine.StateMachine.Transition;
import com.cryptoswap.custody.domain.transfer.model.TransferChangeResult;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class TransferTest {

  private static final String SOME_APPROVAL_ID = "655686880765e37f";

  private static final String HOLDING_ADDRESS = "0xFb6916095ca1df60bB79Ce92cE3Ea74c37c5d359";

  @Test
  void shouldRecordANewRequestInFlightAndClaimedForItsDelivery() {
    // given
    var expected = Transfer.builder()
      .id(UUID.randomUUID())
      .publicId(UUID.randomUUID())
      .idempotencyReference(SWEEP_REQUEST.idempotencyReference())
      .purpose(TransferPurpose.SWEEP_TO_VENUE)
      .exchangeId(SOME_EXCHANGE_ID)
      .amount(CryptoAmount.of("0.5", Asset.ETH))
      .destinationAddress(VENUE_ADDRESS)
      .requestedAt(REQUESTED_AT)
      .claimedUntil(REQUESTED_AT.plus(CLAIM_DURATION))
      .statusHistory(List.of(new StatusHistory(Transfer.Status.SEND_TRIGGERED, REQUESTED_AT.atZone(ZoneOffset.UTC),
        UserDetails.SYSTEM_USER, null)))
      .build();

    // when
    var actual = Transfer.createNew(SWEEP_REQUEST, REQUEST_CLOCK, CLAIM_DURATION);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @Test
  void shouldGiveEachTransferItsOwnIds() {
    // given
    var first = newTransfer(SWEEP_REQUEST);

    // when
    var second = newTransfer(SWEEP_REQUEST);

    // then
    assertThat(List.of(first.id(), first.publicId())).doesNotContainAnyElementsOf(List.of(second.id(),
      second.publicId()));
  }

  @Test
  void shouldCompleteWithTheSendAndPublishItsResult() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var settled = transfer.toBuilder()
      .vendorTransferId(SOME_SENT.vendorTransferId())
      .transactionHash(SOME_SENT.transactionHash())
      .sentToAddress(VENUE_ADDRESS)
      .networkFee(SOME_SENT.networkFee())
      .settledAt(SETTLED_AT)
      .claimedUntil(null)
      .statusHistory(List.of(transfer.statusHistory().getFirst(), new StatusHistory(Transfer.Status.SEND_COMPLETED,
        SETTLED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, null)))
      .build();
    var expected = new TransferChangeResult(settled, new TransferSettled(transfer.publicId(),
      SOME_EXCHANGE_ID.toString(), SWEEP_REQUEST.idempotencyReference(), TransferPurpose.SWEEP_TO_VENUE,
      SOME_EXCHANGE_ID, SWEEP_REQUEST.amount(), VENUE_ADDRESS, null, null, true, SOME_SENT.vendorTransferId(),
      SOME_SENT.transactionHash(), SOME_SENT.networkFee(), null, SETTLED_AT));

    // when
    var actual = transfer.complete(SOME_SENT, SETTLE_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldReportTheHoldingWalletsAddressForAMoveToIt() {
    // given
    var move = newTransfer(requestTransferBuilder().purpose(TransferPurpose.MOVE_TO_HOLDING).destinationAddress(null)
      .build());
    var sent = new SentTransfer(SOME_SENT.vendorTransferId(), SOME_SENT.transactionHash(), HOLDING_ADDRESS,
      SOME_SENT.networkFee());
    var expected = new TransferSettled(move.publicId(), SOME_EXCHANGE_ID.toString(), move.idempotencyReference(),
      TransferPurpose.MOVE_TO_HOLDING, SOME_EXCHANGE_ID, move.amount(), HOLDING_ADDRESS, null, null, true,
      SOME_SENT.vendorTransferId(), SOME_SENT.transactionHash(), SOME_SENT.networkFee(), null, SETTLED_AT);

    // when
    var actual = move.complete(sent, SETTLE_CLOCK);

    // then
    assertThat(actual.event()).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldCompleteWithoutAFeeTheVendorHasNotReported() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var sent = new SentTransfer(SOME_SENT.vendorTransferId(), SOME_SENT.transactionHash(), VENUE_ADDRESS, null);
    var expected = new TransferSettled(transfer.publicId(), SOME_EXCHANGE_ID.toString(),
      SWEEP_REQUEST.idempotencyReference(), TransferPurpose.SWEEP_TO_VENUE, SOME_EXCHANGE_ID, SWEEP_REQUEST.amount(),
      VENUE_ADDRESS, null, null, true, SOME_SENT.vendorTransferId(), SOME_SENT.transactionHash(), null, null,
      SETTLED_AT);

    // when
    var actual = transfer.complete(sent, SETTLE_CLOCK);

    // then
    assertThat(actual.event()).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldCutAFailureReasonToWhatItsColumnHolds() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var cut = "x".repeat(Transfer.MAX_REASON_LENGTH - 3) + "...";
    var expected = transfer.fail(cut, SETTLE_CLOCK);

    // when
    var actual = transfer.fail("x".repeat(Transfer.MAX_REASON_LENGTH + 45), SETTLE_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldKeepAFailureReasonThatFitsItsColumn() {
    // given
    var reason = "y".repeat(Transfer.MAX_REASON_LENGTH);

    // when
    var actual = Transfer.bounded(reason);

    // then
    assertThat(actual).isEqualTo(reason);
  }

  @Test
  void shouldNotCutACharacterInTwoWhenCuttingAReason() {
    // given
    var reason = "z".repeat(Transfer.MAX_REASON_LENGTH - 4) + "\uD83D\uDE00" + "z".repeat(10);

    // when
    var actual = Transfer.bounded(reason);

    // then
    assertThat(actual).isEqualTo("z".repeat(Transfer.MAX_REASON_LENGTH - 4) + "...");
  }

  @Test
  void shouldFailWithTheReasonAndPublishItsResult() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var settled = transfer.toBuilder()
      .failureReason(SOME_REFUSAL)
      .settledAt(SETTLED_AT)
      .claimedUntil(null)
      .statusHistory(List.of(transfer.statusHistory().getFirst(), new StatusHistory(Transfer.Status.SEND_FAILED,
        SETTLED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, SOME_REFUSAL)))
      .build();
    var expected = new TransferChangeResult(settled, new TransferSettled(transfer.publicId(),
      SOME_EXCHANGE_ID.toString(), SWEEP_REQUEST.idempotencyReference(), TransferPurpose.SWEEP_TO_VENUE,
      SOME_EXCHANGE_ID, SWEEP_REQUEST.amount(), VENUE_ADDRESS, null, null, false, null, null, null, SOME_REFUSAL,
      SETTLED_AT));

    // when
    var actual = transfer.fail(SOME_REFUSAL, SETTLE_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToSettleASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(() -> settled.complete(SOME_SENT, SETTLE_CLOCK))
      .isInstanceOf(TransferStateMachineException.class)
      .hasMessage("Transfer %s cannot move from %s to SEND_COMPLETED".formatted(settled.publicId(),
        settled.getCurrentState()));
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToFailASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(() -> settled.fail(SOME_REFUSAL, SETTLE_CLOCK))
      .isInstanceOf(TransferStateMachineException.class)
      .hasMessage("Transfer %s cannot move from %s to SEND_FAILED".formatted(settled.publicId(),
        settled.getCurrentState()));
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToRecordASendAttemptOfASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(() -> settled.recordSendAttempt(SETTLE_CLOCK, CLAIM_DURATION))
      .isInstanceOf(TransferRuleViolationException.class)
      .hasMessage("Transfer %s is %s, not in flight".formatted(settled.publicId(),
        settled.getCurrentState()));
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToClaimASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(() -> settled.claim(SETTLE_CLOCK, CLAIM_DURATION))
      .isInstanceOf(TransferRuleViolationException.class)
      .hasMessage("Transfer %s is %s, not in flight".formatted(settled.publicId(),
        settled.getCurrentState()));
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToUnclaimASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(settled::unclaim)
      .isInstanceOf(TransferRuleViolationException.class)
      .hasMessage("Transfer %s is %s, not in flight".formatted(settled.publicId(),
        settled.getCurrentState()));
  }

  private static Stream<Arguments> settledTransfers() {
    return Stream.of(Arguments.of(completedTransfer(SWEEP_REQUEST)), Arguments.of(failedTransfer(SWEEP_REQUEST)));
  }

  @Test
  void shouldAllowExactlyItsListedTransitions() {
    // when
    var transitions = Transfer.STATE_MACHINE.transitions();

    // then
    assertThat(transitions).containsExactlyInAnyOrder(
      new Transition<>(Transfer.Status.SEND_TRIGGERED, Transfer.Status.SEND_COMPLETED),
      new Transition<>(Transfer.Status.SEND_TRIGGERED, Transfer.Status.SEND_FAILED));
  }

  @Test
  void shouldMapEachStatusToOneExternalStatus() {
    // given
    var expected = Map.of(
      Transfer.Status.SEND_TRIGGERED, Transfer.ExternalStatus.PROCESSING,
      Transfer.Status.SEND_COMPLETED, Transfer.ExternalStatus.COMPLETED,
      Transfer.Status.SEND_FAILED, Transfer.ExternalStatus.FAILED);

    // when
    var actual = Arrays.stream(Transfer.Status.values())
      .collect(Collectors.toMap(status -> status, Transfer.Status::external));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldMarkOnlyTheSettledExternalStatusesFinal() {
    // when
    var finals = Arrays.stream(Transfer.ExternalStatus.values()).filter(Transfer.ExternalStatus::isFinalState)
      .toList();

    // then
    assertThat(finals).containsExactly(Transfer.ExternalStatus.COMPLETED, Transfer.ExternalStatus.FAILED);
  }

  @ParameterizedTest
  @MethodSource("claimTimes")
  void shouldHoldItsClaimUntilItEnds(Instant now, boolean claimed) {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);

    // when
    var actual = transfer.isClaimedAt(now);

    // then
    assertThat(actual).isEqualTo(claimed);
  }

  private static Stream<Arguments> claimTimes() {
    return Stream.of(Arguments.of(REQUESTED_AT, true), Arguments.of(CLAIM_ENDED_AT, false));
  }

  @Test
  void shouldGiveUpItsClaim() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var expected = new TransferChangeResult(transfer.toBuilder().claimedUntil(null).build(), null);

    // when
    var actual = transfer.unclaim();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldBeClaimedAgainByALaterDelivery() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var expected = new TransferChangeResult(
      transfer.toBuilder().claimedUntil(CLAIM_ENDED_AT.plus(CLAIM_DURATION)).build(), null);

    // when
    var actual = transfer.claim(CLAIM_ENDED_CLOCK, CLAIM_DURATION);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldRecordItsFirstSendAttemptAndBeClaimedForTheSend() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var expected = new TransferChangeResult(transfer.toBuilder().sendAttemptedAt(SETTLED_AT)
      .claimedUntil(SETTLED_AT.plus(CLAIM_DURATION)).build(), null);

    // when
    var actual = transfer.recordSendAttempt(SETTLE_CLOCK, CLAIM_DURATION);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldKeepTheFirstSendAttemptWhenALaterDeliverySends() {
    // given
    var attempted = attemptedTransfer(SWEEP_REQUEST);
    var expected = new TransferChangeResult(attempted.toBuilder().sendAttemptedAt(REQUESTED_AT)
      .claimedUntil(CLAIM_ENDED_AT.plus(CLAIM_DURATION)).build(), null);

    // when
    var actual = attempted.recordSendAttempt(CLAIM_ENDED_CLOCK, CLAIM_DURATION);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldForgetASendAttemptTheVendorDidNotTake() {
    // given
    var attempted = attemptedTransfer(SWEEP_REQUEST);
    var expected = new TransferChangeResult(attempted.toBuilder().sendAttemptedAt(null).build(), null);

    // when
    var actual = attempted.forgetSendAttempt();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldRecordThatTheVendorHoldsTheSendForAnApproval() {
    // given
    var attempted = attemptedTransfer(SWEEP_REQUEST);
    var expected = new TransferChangeResult(attempted.toBuilder().pendingApprovalId(SOME_APPROVAL_ID).build(), null);

    // when
    var actual = attempted.recordAwaitingApproval(SOME_APPROVAL_ID);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldTellWhetherTheVendorHoldsTheSendForAnApproval() {
    // given
    var transfers = List.of(attemptedTransfer(SWEEP_REQUEST),
      attemptedTransfer(SWEEP_REQUEST).recordAwaitingApproval(SOME_APPROVAL_ID).transfer());

    // when
    var awaiting = transfers.stream().map(Transfer::awaitingApproval).toList();

    // then
    assertThat(awaiting).containsExactly(false, true);
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToRecordAnApprovalForASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(() -> settled.recordAwaitingApproval(SOME_APPROVAL_ID))
      .isInstanceOf(TransferRuleViolationException.class)
      .hasMessage("Transfer %s is %s, not in flight".formatted(settled.publicId(), settled.getCurrentState()));
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToForgetASendAttemptOfASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(settled::forgetSendAttempt)
      .isInstanceOf(TransferRuleViolationException.class)
      .hasMessage("Transfer %s is %s, not in flight".formatted(settled.publicId(), settled.getCurrentState()));
  }

  @Test
  void shouldTellWhetherASendWasAttempted() {
    // given
    var transfers = List.of(newTransfer(SWEEP_REQUEST), attemptedTransfer(SWEEP_REQUEST));

    // when
    var attempted = transfers.stream().map(Transfer::sendAttempted).toList();

    // then
    assertThat(attempted).containsExactly(false, true);
  }

  @Test
  void shouldHoldTheDepositItReturns() {
    // given
    var transfer = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS));
    var expected = new TransferChangeResult(
      transfer.toBuilder().returnedDepositTransferId(transfer.depositTransferId()).build(), null);

    // when
    var actual = transfer.holdDeposit();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldKeepTheDepositHeldWhenTheReturnIsSent() {
    // given
    var transfer = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS));
    var held = transfer.holdDeposit().transfer();
    var expected = transfer.complete(SOME_SENT, SETTLE_CLOCK).transfer().toBuilder()
      .returnedDepositTransferId(transfer.depositTransferId()).build();

    // when
    var actual = held.complete(SOME_SENT, SETTLE_CLOCK);

    // then
    assertThat(actual.transfer()).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldReleaseTheDepositWhenTheReturnFails() {
    // given
    var transfer = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS));
    var held = transfer.holdDeposit().transfer();
    var expected = transfer.fail(SOME_REFUSAL, SETTLE_CLOCK);

    // when
    var actual = held.fail(SOME_REFUSAL, SETTLE_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldRefuseToHoldADepositForATransferThatReturnsNone() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);

    // when / then
    assertThatThrownBy(transfer::holdDeposit)
      .isInstanceOf(TransferPurposeException.class)
      .hasMessage("Transfer %s returns no deposit".formatted(transfer.publicId()));
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToHoldADepositForASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(settled::holdDeposit)
      .isInstanceOf(TransferRuleViolationException.class)
      .hasMessage("Transfer %s is %s, not in flight".formatted(settled.publicId(),
        settled.getCurrentState()));
  }

  @Test
  void shouldOrderTheSendFromItsPurposesWalletUnderItsPublicId() {
    // given
    var transfer = newTransfer(requestTransferBuilder().purpose(TransferPurpose.REFUND_FROM_HOLDING).build());

    // when
    var order = transfer.order();

    // then
    assertThat(order).isEqualTo(new TransferOrder(transfer.publicId().toString(), transfer.amount(),
      WalletSource.HOLDING, VENUE_ADDRESS));
  }

  @Test
  void shouldBeKeyedByTheDepositAddressWhenNoExchangeHeldTheDeposit() {
    // given
    var transfer = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS));

    // when
    var keys = List.of(transfer.key(), newTransfer(SWEEP_REQUEST).key());

    // then
    assertThat(keys).containsExactly(SOME_ETH_ADDRESS, SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldMatchTheSameRequestWithAnAmountWrittenDifferently() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var same = requestTransferBuilder().amount(CryptoAmount.of("0.50", Asset.ETH)).build();

    // when
    var matches = transfer.matches(same);

    // then
    assertThat(matches).isTrue();
  }

  @ParameterizedTest
  @MethodSource("otherRequests")
  void shouldNotMatchAnotherTransferUnderTheSameReference(RequestTransfer other) {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);

    // when
    var matches = transfer.matches(other);

    // then
    assertThat(matches).isFalse();
  }

  private static Stream<Arguments> otherRequests() {
    return Stream.of(
      Arguments.of(requestTransferBuilder().purpose(TransferPurpose.REFUND).build()),
      Arguments.of(requestTransferBuilder().exchangeId(UUID.randomUUID()).build()),
      Arguments.of(requestTransferBuilder().amount(CryptoAmount.of("0.5", Asset.USDT_ERC20)).build()),
      Arguments.of(requestTransferBuilder().amount(CryptoAmount.of("0.6", Asset.ETH)).build()),
      Arguments.of(requestTransferBuilder().destinationAddress(SOME_ETH_ADDRESS).build()),
      Arguments.of(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)));
  }

  @Test
  void shouldRefuseATransferKeyedByNothing() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);

    // when / then
    assertThatThrownBy(() -> transfer.toBuilder().exchangeId(null).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer is keyed by an Exchange ID or a Deposit Address");
  }

  @Test
  void shouldRefuseATransferWithoutStatus() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);

    // when / then
    assertThatThrownBy(() -> transfer.toBuilder().statusHistory(List.of()).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer has at least one status");
  }
}

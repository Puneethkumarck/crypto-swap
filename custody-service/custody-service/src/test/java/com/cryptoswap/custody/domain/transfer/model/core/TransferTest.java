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
import com.cryptoswap.custody.domain.exceptions.TransferStateMachineException;
import com.cryptoswap.custody.domain.statemachine.StateMachine.Transition;
import com.cryptoswap.custody.domain.transfer.model.TransferChangeResult;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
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
  void shouldRefuseToClaimASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(() -> settled.claim(SETTLE_CLOCK, CLAIM_DURATION))
      .isInstanceOf(TransferStateMachineException.class)
      .hasMessage("Transfer %s cannot move from %s to SEND_TRIGGERED".formatted(settled.publicId(),
        settled.getCurrentState()));
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToUnclaimASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(settled::unclaim)
      .isInstanceOf(TransferStateMachineException.class)
      .hasMessage("Transfer %s cannot move from %s to SEND_TRIGGERED".formatted(settled.publicId(),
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

  @Test
  void shouldHoldItsClaimUntilItEnds() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);

    // when
    var claimed = List.of(transfer.isClaimedAt(REQUESTED_AT), transfer.isClaimedAt(CLAIM_ENDED_AT),
      transfer.unclaim().isClaimedAt(REQUESTED_AT));

    // then
    assertThat(claimed).containsExactly(true, false, false);
  }

  @Test
  void shouldBeClaimedAgainByALaterDelivery() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);
    var expected = transfer.toBuilder().claimedUntil(CLAIM_ENDED_AT.plus(CLAIM_DURATION)).build();

    // when
    var actual = transfer.claim(CLAIM_ENDED_CLOCK, CLAIM_DURATION);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldHoldTheDepositItReturns() {
    // given
    var transfer = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS));
    var expected = transfer.toBuilder().returnedDepositTransferId(transfer.depositTransferId()).build();

    // when
    var actual = transfer.holdDeposit();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldKeepTheDepositHeldWhenTheReturnIsSent() {
    // given
    var held = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)).holdDeposit();

    // when
    var sent = held.complete(SOME_SENT, SETTLE_CLOCK).transfer();

    // then
    assertThat(sent.returnedDepositTransferId()).isEqualTo(held.depositTransferId());
  }

  @Test
  void shouldReleaseTheDepositWhenTheReturnFails() {
    // given
    var held = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)).holdDeposit();

    // when
    var failed = held.fail(SOME_REFUSAL, SETTLE_CLOCK).transfer();

    // then
    assertThat(failed.returnedDepositTransferId()).isNull();
  }

  @Test
  void shouldRefuseToHoldADepositForATransferThatReturnsNone() {
    // given
    var transfer = newTransfer(SWEEP_REQUEST);

    // when / then
    assertThatThrownBy(transfer::holdDeposit)
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Transfer %s returns no deposit".formatted(transfer.publicId()));
  }

  @ParameterizedTest
  @MethodSource("settledTransfers")
  void shouldRefuseToHoldADepositForASettledTransfer(Transfer settled) {
    // when / then
    assertThatThrownBy(settled::holdDeposit)
      .isInstanceOf(TransferStateMachineException.class)
      .hasMessage("Transfer %s cannot move from %s to SEND_TRIGGERED".formatted(settled.publicId(),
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

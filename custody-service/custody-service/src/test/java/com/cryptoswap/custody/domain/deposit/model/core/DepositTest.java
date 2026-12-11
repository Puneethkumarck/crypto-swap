package com.cryptoswap.custody.domain.deposit.model.core;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.FIRST_SEEN_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SEEN_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.credit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.deposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.droppedDeposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.droppedTransfer;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.ETH_CONFIRMATIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.UserDetails;
import com.cryptoswap.custody.domain.deposit.model.DepositChangeResult;
import com.cryptoswap.custody.domain.deposit.model.events.DepositDropped;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.domain.exceptions.DepositStateMachineException;
import com.cryptoswap.custody.domain.statemachine.StateMachine.Transition;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DepositTest {

  @Test
  void shouldRecordADepositAsTheVendorReportsItWhenFirstSeen() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));

    // when
    var actual = Deposit.createNew(deposit(0, credit), credit, SOME_EXCHANGE_ID, ETH_CONFIRMATIONS, SEEN_CLOCK);

    // then
    var deposit = new Deposit(actual.deposit().id(), actual.deposit().publicId(), null, SOME_TRANSFER_ID,
      SOME_ETH_ADDRESS, SOME_EXCHANGE_ID, eth("0.5"), SOME_TX_HASH, 0, ETH_CONFIRMATIONS, FIRST_SEEN_AT,
      FIRST_SEEN_AT,
      List.of(new StatusHistory(Deposit.Status.SEEN, FIRST_SEEN_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER,
        null)));
    var expected = new DepositChangeResult(deposit, new DepositNotified(deposit.publicId(), SOME_EXCHANGE_ID,
      SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 0, eth("0.5"), FIRST_SEEN_AT));
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldTakeTheVendorsLatestReportWhenConfirmationsRise() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0);
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var later = new IncomingTransfer(SOME_TRANSFER_ID, OTHER_TX_HASH, 3, true, IncomingTransfer.ReceiveState.LIVE,
      "confirmed", List.of(credit));

    // when
    var actual = seen.confirmedFurther(later, credit, CONFIRM_CLOCK);

    // then
    var changed = seen.toBuilder().transactionHash(OTHER_TX_HASH).confirmations(3).updatedAt(CONFIRMED_AT).build();
    assertThat(actual).contains(new DepositChangeResult(changed, changed.notified()));
  }

  @Test
  void shouldKeepItsInstantsToTheMicrosecondAsTheDatabaseDoes() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var clock = Clock.fixed(Instant.parse("2026-12-01T09:00:00.123456789Z"), ZoneOffset.UTC);

    // when
    var actual = Deposit.createNew(deposit(0, credit), credit, SOME_EXCHANGE_ID, ETH_CONFIRMATIONS, clock).deposit();

    // then
    assertThat(List.of(actual.firstSeenAt(), actual.updatedAt(), actual.statusHistory().getLast().changedAt()
      .toInstant())).containsOnly(Instant.parse("2026-12-01T09:00:00.123456Z"));
  }

  @ParameterizedTest
  @ValueSource(ints = {2, 3})
  void shouldChangeNothingWhenConfirmationsDoNotRise(int reported) {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 3);
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));

    // when
    var actual = seen.confirmedFurther(deposit(reported, credit), credit, CONFIRM_CLOCK);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAnnounceTheDepositWithItsExchange() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 1);

    // when
    var actual = seen.notified();

    // then
    var expected = new DepositNotified(seen.publicId(), SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, 1, eth("0.5"), FIRST_SEEN_AT);
    assertThat(actual).isEqualTo(expected);
    assertThat(actual.key()).isEqualTo(SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldKeyADepositNoExchangeHoldsByItsAddress() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 0);

    // when
    var actual = seen.notified();

    // then
    assertThat(actual.exchangeId()).isNull();
    assertThat(actual.key()).isEqualTo(SOME_ETH_ADDRESS);
  }

  @Test
  void shouldDropADepositWithTheVendorsStateAsTheReasonAndAnnounceIt() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 3);

    // when
    var actual = seen.drop(droppedTransfer(), CONFIRM_CLOCK);

    // then
    var dropped = seen.toBuilder().updatedAt(CONFIRMED_AT).statusHistory(List.of(seen.statusHistory().getFirst(),
      new StatusHistory(Deposit.Status.DROPPED, CONFIRMED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER,
        "The custody vendor reports the transfer removed")))
      .build();
    var expected = new DepositChangeResult(dropped, new DepositDropped(seen.publicId(), SOME_EXCHANGE_ID,
      SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, eth("0.5"), CONFIRMED_AT));
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldKeyTheDropOfADepositNoExchangeHoldsByItsAddress() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 0);

    // when
    var actual = (DepositDropped) seen.drop(droppedTransfer(), CONFIRM_CLOCK).event();

    // then
    assertThat(actual.key()).isEqualTo(SOME_ETH_ADDRESS);
  }

  @Test
  void shouldRefuseToDropADepositTwice() {
    // given
    var dropped = droppedDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID);

    // when/then
    assertThatThrownBy(() -> dropped.drop(droppedTransfer(), CONFIRM_CLOCK))
      .isInstanceOf(DepositStateMachineException.class)
      .hasMessage("Deposit %s cannot move from DROPPED to DROPPED".formatted(dropped.publicId()));
  }

  @Test
  void shouldGainNoConfirmationsOnceDropped() {
    // given
    var dropped = droppedDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID);
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));

    // when
    var actual = dropped.confirmedFurther(deposit(12, credit), credit, CONFIRM_CLOCK);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAllowExactlyItsListedTransitions() {
    // when
    var transitions = Deposit.STATE_MACHINE.transitions();

    // then
    assertThat(transitions).containsExactly(new Transition<>(Deposit.Status.SEEN, Deposit.Status.DROPPED));
  }

  @Test
  void shouldMapEachStatusToOneExternalStatus() {
    // given
    var expected = Map.of(Deposit.Status.SEEN, Deposit.ExternalStatus.LIVE,
      Deposit.Status.DROPPED, Deposit.ExternalStatus.DROPPED);

    // when
    var actual = Arrays.stream(Deposit.Status.values())
      .collect(Collectors.toMap(status -> status, Deposit.Status::external));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldTreatOnlyADroppedDepositAsFinal() {
    // when
    var actual = Arrays.stream(Deposit.ExternalStatus.values())
      .collect(Collectors.toMap(status -> status, Deposit.ExternalStatus::isFinalState));

    // then
    assertThat(actual).isEqualTo(Map.of(Deposit.ExternalStatus.LIVE, false, Deposit.ExternalStatus.DROPPED, true));
  }

  @Test
  void shouldRefuseADepositWithoutAStatus() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0);

    // when/then
    assertThatThrownBy(() -> seen.toBuilder().statusHistory(List.of()).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A deposit has at least one status");
  }
}

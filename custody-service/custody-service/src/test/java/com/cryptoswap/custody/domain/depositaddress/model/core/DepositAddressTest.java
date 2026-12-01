package com.cryptoswap.custody.domain.depositaddress.model.core;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGNED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGN_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.CLAIM;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ISSUED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ISSUE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.abandonedSlot;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.reservedSlot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.DepositAddressTransitionException;
import java.util.List;
import org.junit.jupiter.api.Test;

class DepositAddressTest {

  @Test
  void shouldCreateAFreeAddress() {
    // given
    var expected = DepositAddress.builder()
      .asset(Asset.ETH)
      .address(SOME_ETH_ADDRESS)
      .issuedAt(ISSUED_AT)
      .build();

    // when
    var actual = DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id").isEqualTo(expected);
    assertThat(actual.id()).isNotNull();
    assertThat(List.of(actual.isHeld(), actual.isFilled())).containsExactly(false, true);
  }

  @Test
  void shouldGiveEachNewAddressItsOwnId() {
    // when
    var first = DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);
    var second = DepositAddress.reserveFor(Asset.ETH, SOME_EXCHANGE_ID, ISSUE_CLOCK, CLAIM);

    // then
    assertThat(first.id()).isNotNull().isNotEqualTo(second.id());
    assertThat(second.id()).isNotNull();
  }

  @Test
  void shouldAssignAFreeAddressToAnExchange() {
    // given
    var free = DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);
    var expected = free.toBuilder().exchangeId(SOME_EXCHANGE_ID).assignedAt(ASSIGNED_AT).build();

    // when
    var actual = free.assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    assertThat(actual.isHeld()).isTrue();
  }

  @Test
  void shouldRefuseToAssignAHeldAddress() {
    // given
    var held = DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK).assignTo(SOME_EXCHANGE_ID,
      ASSIGN_CLOCK);

    // when / then
    assertThatThrownBy(() -> held.assignTo(OTHER_EXCHANGE_ID, ASSIGN_CLOCK))
      .isInstanceOf(DepositAddressTransitionException.class)
      .hasMessage("Deposit Address %s is already held by Exchange %s".formatted(held.id(), SOME_EXCHANGE_ID));
  }

  @Test
  void shouldReserveASlotForAnExchangeUntilItsClaimEnds() {
    // given
    var expected = DepositAddress.builder()
      .asset(Asset.ETH)
      .exchangeId(SOME_EXCHANGE_ID)
      .claimedUntil(ASSIGNED_AT.plus(CLAIM))
      .build();

    // when
    var actual = DepositAddress.reserveFor(Asset.ETH, SOME_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id").isEqualTo(expected);
    assertThat(List.of(actual.isHeld(), actual.isFilled(), actual.isReservedFor(SOME_EXCHANGE_ID),
      actual.isReservedFor(OTHER_EXCHANGE_ID))).containsExactly(true, false, true, false);
  }

  @Test
  void shouldHoldAClaimUntilItEnds() {
    // given
    var reserved = DepositAddress.reserveFor(Asset.ETH, SOME_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM);
    var end = ASSIGNED_AT.plus(CLAIM);

    // when
    var claims = List.of(reserved.isClaimedAt(end.minusNanos(1)), reserved.isClaimedAt(end),
      DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK).isClaimedAt(ISSUED_AT));

    // then
    assertThat(claims).containsExactly(true, false, false);
  }

  @Test
  void shouldHandAnAbandonedSlotToAnotherExchange() {
    // given
    var abandoned = abandonedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var expected = abandoned.toBuilder()
      .exchangeId(OTHER_EXCHANGE_ID)
      .claimedUntil(ASSIGNED_AT.plus(CLAIM))
      .build();

    // when
    var actual = abandoned.claimFor(OTHER_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldRefuseToClaimASlotWhoseClaimIsLive() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);

    // when / then
    assertThatThrownBy(() -> reserved.claimFor(OTHER_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM))
      .isInstanceOf(DepositAddressTransitionException.class)
      .hasMessage("Deposit Address slot %s is still claimed by Exchange %s".formatted(reserved.id(),
        SOME_EXCHANGE_ID));
  }

  @Test
  void shouldRefuseToClaimAFilledSlot() {
    // given
    var free = DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);

    // when / then
    assertThatThrownBy(() -> free.claimFor(OTHER_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM))
      .isInstanceOf(DepositAddressTransitionException.class)
      .hasMessage("Deposit Address slot %s already has an address".formatted(free.id()));
  }

  @Test
  void shouldFillTheIssuedAddressIntoTheReservation() {
    // given
    var reserved = abandonedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var expected = reserved.toBuilder()
      .address(SOME_ETH_ADDRESS)
      .claimedUntil(null)
      .issuedAt(ASSIGNED_AT)
      .assignedAt(ASSIGNED_AT)
      .build();

    // when
    var actual = reserved.fillIn(SOME_ETH_ADDRESS, ASSIGN_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    assertThat(List.of(actual.isFilled(), actual.isReservedFor(SOME_EXCHANGE_ID))).containsExactly(true, false);
  }

  @Test
  void shouldRefuseToFillASlotTwice() {
    // given
    var filled = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID).fillIn(SOME_ETH_ADDRESS, ASSIGN_CLOCK);

    // when / then
    assertThatThrownBy(() -> filled.fillIn(OTHER_ETH_ADDRESS, ASSIGN_CLOCK))
      .isInstanceOf(DepositAddressTransitionException.class)
      .hasMessage("Deposit Address slot %s already has an address".formatted(filled.id()));
  }

  @Test
  void shouldReleaseAHeldAddressBackToFree() {
    // given
    var free = DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);
    var held = free.assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK);

    // when
    var actual = held.release();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(free);
  }

  @Test
  void shouldTellWhetherAnExchangeHoldsTheAddress() {
    // given
    var held = DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK).assignTo(SOME_EXCHANGE_ID,
      ASSIGN_CLOCK);
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);

    // when
    var answers = List.of(held.isHeldBy(SOME_EXCHANGE_ID), held.isHeldBy(OTHER_EXCHANGE_ID),
      reserved.isHeldBy(SOME_EXCHANGE_ID));

    // then
    assertThat(answers).containsExactly(true, false, false);
  }

  @Test
  void shouldRefuseToReleaseAFreeAddress() {
    // given
    var free = DepositAddress.createNew(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);

    // when / then
    assertThatThrownBy(free::release)
      .isInstanceOf(DepositAddressTransitionException.class)
      .hasMessage("Deposit Address slot %s holds no address for an Exchange".formatted(free.id()));
  }

  @Test
  void shouldRefuseToReleaseAReservation() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);

    // when / then
    assertThatThrownBy(reserved::release)
      .isInstanceOf(DepositAddressTransitionException.class)
      .hasMessage("Deposit Address slot %s holds no address for an Exchange".formatted(reserved.id()));
  }
}

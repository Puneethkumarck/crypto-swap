package com.cryptoswap.custody.domain.depositaddress;

import static com.cryptoswap.custody.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGNED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGN_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.CLAIM;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_CAPACITIES;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_TIMINGS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.abandonedSlot;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.reservedSlot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Assigned;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Claimed;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.InProgress;
import com.cryptoswap.custody.domain.depositaddress.model.events.AssignDepositAddressCommand;
import com.cryptoswap.custody.domain.depositaddress.model.events.ReleaseDepositAddress;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositAddressCommandHandlerTest {

  @Mock
  private DepositAddressRepository repository;

  private DepositAddressCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new DepositAddressCommandHandler(repository, SOME_CAPACITIES, SOME_TIMINGS, ASSIGN_CLOCK);
  }

  // reserve

  @Test
  void shouldReturnTheAddressAnExchangeAlreadyHoldsWithoutLockingThePool() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when
    var actual = handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.ETH));

    // then
    assertThat(actual).isEqualTo(new Assigned(held));
    then(repository).should().findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRefuseAnExchangeThatHoldsAnotherAssetWithoutLockingThePool() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when / then
    assertThatThrownBy(() -> handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.BTC)))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("Exchange %s already holds a Deposit Address for ETH; it cannot be given one for BTC"
        .formatted(SOME_EXCHANGE_ID));
    then(repository).should().findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRefuseAnExchangeThatReservedAnotherAsset() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(reserved));

    // when / then
    assertThatThrownBy(() -> handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.BTC)))
      .isInstanceOf(IdempotencyException.class);
    then(repository).should().findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldReturnTheAddressAssignedWhileWaitingForThePool() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty(), Optional.of(held));

    // when
    var actual = handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.ETH));

    // then
    assertThat(actual).isEqualTo(new Assigned(held));
    then(repository).should().lockPool(Asset.ETH);
    then(repository).should(never()).findFree(Asset.ETH);
  }

  @Test
  void shouldRefuseAnExchangeThatWasGivenAnotherAssetWhileWaiting() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty(), Optional.of(held));

    // when / then
    assertThatThrownBy(() -> handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.USDT_ERC20)))
      .isInstanceOf(IdempotencyException.class);
    then(repository).should(times(2)).findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).should().lockPool(Asset.USDT_ERC20);
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldWaitForAReservationAnotherRequestHolds() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(reserved));

    // when
    var actual = handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.ETH));

    // then
    assertThat(actual).isEqualTo(new InProgress(ASSIGNED_AT.plus(CLAIM)));
    var order = inOrder(repository);
    then(repository).should(order).lockPool(Asset.ETH);
    then(repository).should(order).findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldClaimTheExchangesOwnAbandonedReservationAgain() {
    // given
    var abandoned = abandonedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(abandoned));
    var expected = abandoned.claimFor(SOME_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM);
    given(repository.save(expected)).willReturn(expected);

    // when
    var actual = handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.ETH));

    // then
    assertThat(actual).isEqualTo(new Claimed(expected));
    var order = inOrder(repository);
    then(repository).should(order).lockPool(Asset.ETH);
    then(repository).should(order).save(expected);
  }

  @Test
  void shouldAssignAFreeAddressUnderThePoolLock() {
    // given
    var free = freeAddress(Asset.ETH, SOME_ETH_ADDRESS);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.ETH)).willReturn(Optional.of(free));
    var expected = free.assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK);
    given(repository.save(expected)).willReturn(expected);

    // when
    var actual = handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.ETH));

    // then
    assertThat(actual).isEqualTo(new Assigned(expected));
    assertThat(expected.assignedAt()).isEqualTo(ASSIGNED_AT);
    var order = inOrder(repository);
    then(repository).should(order).lockPool(Asset.ETH);
    then(repository).should(order).save(expected);
    then(repository).should(times(2)).findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).should().findFree(Asset.ETH);
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldHandAnotherExchangesAbandonedReservationToThisExchange() {
    // given
    var abandoned = abandonedSlot(Asset.ETH, OTHER_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.ETH)).willReturn(Optional.empty());
    given(repository.findAbandoned(Asset.ETH, ASSIGNED_AT)).willReturn(Optional.of(abandoned));
    var expected = abandoned.claimFor(SOME_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM);
    given(repository.save(expected)).willReturn(expected);

    // when
    var actual = handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.ETH));

    // then
    assertThat(actual).isEqualTo(new Claimed(expected));
    then(repository).should(times(2)).findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).should().lockPool(Asset.ETH);
    then(repository).should().findFree(Asset.ETH);
    then(repository).should().findAbandoned(Asset.ETH, ASSIGNED_AT);
    then(repository).should().save(expected);
    then(repository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldReserveANewSlotWhileThePoolIsBelowCapacity() {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.empty());
    given(repository.findAbandoned(Asset.BTC, ASSIGNED_AT)).willReturn(Optional.empty());
    given(repository.countSlots(Asset.BTC)).willReturn(1L);
    var expected = DepositAddress.reserveFor(Asset.BTC, SOME_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM);
    given(repository.save(argThatIsEqualIgnoringTimestampsAnd(expected, "id")))
      .willAnswer(invocation -> invocation.getArgument(0));

    // when
    var actual = handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.BTC));

    // then
    assertThat(actual).isInstanceOfSatisfying(Claimed.class, claimed -> assertThat(claimed.slot())
      .usingRecursiveComparison().ignoringFields("id").isEqualTo(expected));
  }

  @Test
  void shouldRefuseWhenThePoolIsFull() {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.empty());
    given(repository.findAbandoned(Asset.BTC, ASSIGNED_AT)).willReturn(Optional.empty());
    given(repository.countSlots(Asset.BTC)).willReturn(2L);

    // when / then
    assertThatThrownBy(() -> handler.reserve(new AssignDepositAddressCommand(SOME_EXCHANGE_ID, Asset.BTC)))
      .isInstanceOf(DepositAddressPoolEmptyException.class)
      .hasMessage("The BTC Deposit Address pool is empty");
    then(repository).should(times(2)).findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).should().lockPool(Asset.BTC);
    then(repository).should().findFree(Asset.BTC);
    then(repository).should().findAbandoned(Asset.BTC, ASSIGNED_AT);
    then(repository).should().countSlots(Asset.BTC);
    then(repository).shouldHaveNoMoreInteractions();
  }

  // fillIn

  @Test
  void shouldFillTheIssuedAddressIntoTheReservationUnderThePoolLock() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    given(repository.findById(reserved.id())).willReturn(Optional.of(reserved));
    var expected = reserved.fillIn(SOME_ETH_ADDRESS, ASSIGN_CLOCK);
    given(repository.save(expected)).willReturn(expected);

    // when
    var actual = handler.fillIn(reserved, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).contains(expected);
    var order = inOrder(repository);
    then(repository).should(order).lockPool(Asset.ETH);
    then(repository).should(order).save(expected);
  }

  @Test
  void shouldKeepAnIssuedAddressFreeWhenItsSlotWasHandedOn() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var handedOn = abandonedSlot(Asset.ETH, SOME_EXCHANGE_ID).claimFor(OTHER_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM);
    given(repository.findById(reserved.id())).willReturn(Optional.of(handedOn));
    given(repository.countSlots(Asset.ETH)).willReturn(2L);
    var expected = DepositAddress.createNew(Asset.ETH, OTHER_ETH_ADDRESS, ASSIGN_CLOCK);

    // when
    var actual = handler.fillIn(reserved, OTHER_ETH_ADDRESS);

    // then
    assertThat(actual).isEmpty();
    then(repository).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id"));
  }

  @Test
  void shouldKeepAnIssuedAddressFreeWhenItsSlotWasReleased() {
    // given
    var reserved = reservedSlot(Asset.BTC, SOME_EXCHANGE_ID);
    given(repository.findById(reserved.id())).willReturn(Optional.empty());
    given(repository.countSlots(Asset.BTC)).willReturn(1L);
    var expected = DepositAddress.createNew(Asset.BTC, SOME_BTC_BECH32_ADDRESS, ASSIGN_CLOCK);

    // when
    var actual = handler.fillIn(reserved, SOME_BTC_BECH32_ADDRESS);

    // then
    assertThat(actual).isEmpty();
    then(repository).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id"));
  }

  @Test
  void shouldNotRecordAnIssuedAddressWhoseSlotIsGoneOnceThePoolIsFull() {
    // given
    var reserved = reservedSlot(Asset.BTC, SOME_EXCHANGE_ID);
    var filledMeanwhile = reserved.fillIn(SOME_BTC_BECH32_ADDRESS, ASSIGN_CLOCK);
    given(repository.findById(reserved.id())).willReturn(Optional.of(filledMeanwhile));
    given(repository.countSlots(Asset.BTC)).willReturn(2L);

    // when
    var actual = handler.fillIn(reserved, SOME_BTC_BECH32_ADDRESS);

    // then
    assertThat(actual).isEmpty();
    then(repository).should().lockPool(Asset.BTC);
    then(repository).should().findById(reserved.id());
    then(repository).should().countSlots(Asset.BTC);
    then(repository).shouldHaveNoMoreInteractions();
  }

  // release

  @Test
  void shouldReleaseAReservationThatIsStillTheExchanges() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    given(repository.findById(reserved.id())).willReturn(Optional.of(reserved));

    // when
    handler.release(reserved);

    // then
    then(repository).should().delete(reserved);
  }

  @ParameterizedTest
  @MethodSource("slotsNoLongerReserved")
  void shouldNotReleaseASlotThatIsNoLongerTheExchangesReservation(Optional<DepositAddress> current) {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    given(repository.findById(reserved.id())).willReturn(current);

    // when
    handler.release(reserved);

    // then
    then(repository).should().findById(reserved.id());
    then(repository).shouldHaveNoMoreInteractions();
  }

  // handle (release)

  @Test
  void shouldReleaseTheAddressTheExchangeHoldsUnderThePoolLock() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    given(repository.findById(held.id())).willReturn(Optional.of(held));
    given(repository.save(held.release())).willReturn(held.release());

    // when
    handler.handle(new ReleaseDepositAddress(SOME_EXCHANGE_ID));

    // then
    var inOrder = inOrder(repository);
    then(repository).should(inOrder).lockPool(Asset.ETH);
    then(repository).should(inOrder).findById(held.id());
    then(repository).should(inOrder).save(held.release());
  }

  @ParameterizedTest
  @MethodSource("slotsNotHeld")
  void shouldReleaseNothingWhenTheExchangeHoldsNoAddress(Optional<DepositAddress> slot) {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(slot);

    // when
    handler.handle(new ReleaseDepositAddress(SOME_EXCHANGE_ID));

    // then
    then(repository).should().findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).shouldHaveNoMoreInteractions();
  }

  // Released already, or only a reservation waiting for its address.
  private static Stream<Arguments> slotsNotHeld() {
    return Stream.of(Arguments.of(Optional.empty()), Arguments.of(Optional.of(reservedSlot(Asset.ETH,
      SOME_EXCHANGE_ID))));
  }

  @Test
  void shouldNotReleaseAnAddressReleasedAndAssignedAgainWhileThePoolWasLocked() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    var reassigned = held.release().assignTo(OTHER_EXCHANGE_ID, ASSIGN_CLOCK);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    given(repository.findById(held.id())).willReturn(Optional.of(reassigned));

    // when
    handler.handle(new ReleaseDepositAddress(SOME_EXCHANGE_ID));

    // then
    then(repository).should().findByExchangeId(SOME_EXCHANGE_ID);
    then(repository).should().lockPool(Asset.ETH);
    then(repository).should().findById(held.id());
    then(repository).shouldHaveNoMoreInteractions();
  }

  // Handed on to another Exchange, filled meanwhile, or already gone.
  private static Stream<Arguments> slotsNoLongerReserved() {
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var handedOn = abandonedSlot(Asset.ETH, SOME_EXCHANGE_ID).claimFor(OTHER_EXCHANGE_ID, ASSIGN_CLOCK, CLAIM);
    return Stream.of(
      Arguments.of(Optional.of(handedOn)),
      Arguments.of(Optional.of(reserved.fillIn(SOME_ETH_ADDRESS, ASSIGN_CLOCK))),
      Arguments.of(Optional.empty()));
  }
}

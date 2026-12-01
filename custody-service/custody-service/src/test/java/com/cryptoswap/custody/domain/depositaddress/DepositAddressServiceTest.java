package com.cryptoswap.custody.domain.depositaddress;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGNED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGN_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.CLAIM;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.POLL_INTERVAL;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_TIMINGS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.reservedSlot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Assigned;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Claimed;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.InProgress;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import java.io.IOException;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositAddressServiceTest {

  private static final ExchangeHoldsDepositAddressException CONCURRENT_RESERVATION = ExchangeHoldsDepositAddressException
    .of(SOME_EXCHANGE_ID, new IllegalStateException("duplicate"));
  private static final WalletServerException VENDOR_DOWN = WalletServerException.whileIssuingAddress(Asset.ETH,
    new IOException("connection refused"));

  @Mock
  private AssignDepositAddressHandler handler;

  @Mock
  private Wallet wallet;

  @Mock
  private Pause pause;

  private DepositAddressService service;

  @BeforeEach
  void setUp() {
    service = new DepositAddressService(handler, wallet, pause, SOME_TIMINGS, ASSIGN_CLOCK);
  }

  @Test
  void shouldAnswerFromThePoolWithoutAskingTheVendor() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(handler.reserve(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(new Assigned(held));

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(held);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldAskTheVendorOnlyAfterTheSlotIsReserved() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var filled = reserved.fillIn(SOME_ETH_ADDRESS, ASSIGN_CLOCK);
    given(handler.reserve(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(new Claimed(reserved));
    given(wallet.issueDepositAddress(Asset.ETH)).willReturn(SOME_ETH_ADDRESS);
    given(handler.fillIn(reserved, SOME_ETH_ADDRESS)).willReturn(Optional.of(filled));

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(filled);
    var order = inOrder(handler, wallet);
    then(handler).should(order).reserve(SOME_EXCHANGE_ID, Asset.ETH);
    then(wallet).should(order).issueDepositAddress(Asset.ETH);
    then(handler).should(order).fillIn(reserved, SOME_ETH_ADDRESS);
    then(handler).should(never()).release(any());
  }

  @Test
  void shouldNotAskTheVendorWhenThePoolIsEmpty() {
    // given
    willThrow(DepositAddressPoolEmptyException.forAsset(Asset.BTC)).given(handler).reserve(SOME_EXCHANGE_ID,
      Asset.BTC);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.BTC))
      .isInstanceOf(DepositAddressPoolEmptyException.class);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldReleaseTheSlotWhenTheVendorFails() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    given(handler.reserve(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(new Claimed(reserved));
    willThrow(VENDOR_DOWN).given(wallet).issueDepositAddress(Asset.ETH);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.ETH)).isSameAs(VENDOR_DOWN);
    then(handler).should().release(reserved);
    then(handler).should(never()).fillIn(any(), any());
  }

  @Test
  void shouldReleaseTheSlotWhenTheFillRollsBack() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var duplicate = new IllegalStateException("duplicate address");
    given(handler.reserve(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(new Claimed(reserved));
    given(wallet.issueDepositAddress(Asset.ETH)).willReturn(SOME_ETH_ADDRESS);
    willThrow(duplicate).given(handler).fillIn(reserved, SOME_ETH_ADDRESS);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.ETH)).isSameAs(duplicate);
    then(handler).should().release(reserved);
  }

  @Test
  void shouldKeepTheFirstFailureWhenTheReleaseFailsToo() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var releaseFailure = new IllegalStateException("database unreachable");
    given(handler.reserve(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(new Claimed(reserved));
    willThrow(VENDOR_DOWN).given(wallet).issueDepositAddress(Asset.ETH);
    willThrow(releaseFailure).given(handler).release(reserved);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.ETH))
      .isSameAs(VENDOR_DOWN)
      .satisfies(failure -> assertThat(failure.getSuppressed()).containsExactly(releaseFailure));
  }

  @Test
  void shouldStartAgainWhenTheSlotWasLostDuringTheVendorCall() {
    // given
    var lost = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var held = heldAddress(Asset.ETH, OTHER_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(handler.reserve(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(new Claimed(lost), new Assigned(held));
    given(wallet.issueDepositAddress(Asset.ETH)).willReturn(SOME_ETH_ADDRESS);
    given(handler.fillIn(lost, SOME_ETH_ADDRESS)).willReturn(Optional.empty());

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(held);
    then(handler).should(times(2)).reserve(SOME_EXCHANGE_ID, Asset.ETH);
  }

  @Test
  void shouldWaitWithoutAskingTheVendorWhileAnotherRequestHoldsTheReservation() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    var inProgress = new InProgress(ASSIGNED_AT.plus(CLAIM));
    given(handler.reserve(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(inProgress, inProgress, new Assigned(held));

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(held);
    then(pause).should(times(2)).pause(POLL_INTERVAL);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldStartAgainWhenAConcurrentReservationForTheExchangeCommittedFirst() {
    // given
    willThrow(CONCURRENT_RESERVATION).willThrow(
      IdempotencyException.exchangeHoldsAnotherAsset(SOME_EXCHANGE_ID, Asset.ETH, Asset.BTC))
      .given(handler).reserve(SOME_EXCHANGE_ID, Asset.BTC);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.BTC)).isInstanceOf(IdempotencyException.class);
    then(handler).should(times(2)).reserve(SOME_EXCHANGE_ID, Asset.BTC);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldStopWaitingAfterTheLongestWait() {
    // given
    var clock = mock(Clock.class);
    var start = ASSIGNED_AT;
    given(clock.instant()).willReturn(start, start.plus(SOME_TIMINGS.longestWait()),
      start.plus(SOME_TIMINGS.longestWait()).plusMillis(1));
    service = new DepositAddressService(handler, wallet, pause, SOME_TIMINGS, clock);
    given(handler.reserve(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(new InProgress(start.plus(CLAIM)));

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.ETH))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Gave up waiting for the ETH Deposit Address of Exchange %s after %s"
        .formatted(SOME_EXCHANGE_ID, SOME_TIMINGS.longestWait()));
    then(pause).should(times(1)).pause(POLL_INTERVAL);
  }
}

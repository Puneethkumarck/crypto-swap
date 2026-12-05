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
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddressPool;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolLowLevels;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Assigned;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Claimed;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.InProgress;
import com.cryptoswap.custody.domain.depositaddress.model.events.AssignDepositAddressCommand;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.DepositAddressWaitException;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class DepositAddressServiceTest {

  // ETH alerts below 2 remaining; BTC never alerts.
  private static final PoolLowLevels LOW_LEVELS = new PoolLowLevels(Map.of(Asset.BTC, 0, Asset.ETH, 2,
    Asset.USDT_ERC20, 0, Asset.USDC_ERC20, 0));
  private static final DepositAddressPool FULL_ETH_POOL = new DepositAddressPool(Asset.ETH, 3, 3);

  private static final ExchangeHoldsDepositAddressException CONCURRENT_RESERVATION = ExchangeHoldsDepositAddressException
    .of(SOME_EXCHANGE_ID, new IllegalStateException("duplicate"));
  private static final AssignDepositAddressCommand ETH_COMMAND = new AssignDepositAddressCommand(SOME_EXCHANGE_ID,
    Asset.ETH);
  private static final AssignDepositAddressCommand BTC_COMMAND = new AssignDepositAddressCommand(SOME_EXCHANGE_ID,
    Asset.BTC);
  private static final WalletServerException VENDOR_DOWN = WalletServerException.whileIssuingAddress(Asset.ETH,
    new IOException("connection refused"));

  @Mock
  private DepositAddressCommandHandler handler;

  @Mock
  private Wallet wallet;

  @Mock
  private Pause pause;

  @Mock
  private DepositAddressPoolQueryHandler pools;

  private DepositAddressService service;

  @BeforeEach
  void setUp() {
    service = new DepositAddressService(handler, wallet, pause, SOME_TIMINGS, ASSIGN_CLOCK, pools, LOW_LEVELS);
  }

  @Test
  void shouldAnswerFromThePoolWithoutAskingTheVendor() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(handler.reserve(ETH_COMMAND)).willReturn(new Assigned(held));
    given(pools.poolOf(Asset.ETH)).willReturn(FULL_ETH_POOL);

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
    given(handler.reserve(ETH_COMMAND)).willReturn(new Claimed(reserved));
    given(wallet.issueDepositAddress(Asset.ETH)).willReturn(SOME_ETH_ADDRESS);
    given(handler.fillIn(reserved, SOME_ETH_ADDRESS)).willReturn(Optional.of(filled));
    given(pools.poolOf(Asset.ETH)).willReturn(FULL_ETH_POOL);

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(filled);
    var order = inOrder(handler, wallet);
    then(handler).should(order).reserve(ETH_COMMAND);
    then(wallet).should(order).issueDepositAddress(Asset.ETH);
    then(handler).should(order).fillIn(reserved, SOME_ETH_ADDRESS);
    then(handler).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldNotAskTheVendorWhenThePoolIsEmpty() {
    // given
    willThrow(DepositAddressPoolEmptyException.forAsset(Asset.BTC)).given(handler).reserve(BTC_COMMAND);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.BTC))
      .isInstanceOf(DepositAddressPoolEmptyException.class);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldReleaseTheSlotWhenTheVendorFails() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    given(handler.reserve(ETH_COMMAND)).willReturn(new Claimed(reserved));
    willThrow(VENDOR_DOWN).given(wallet).issueDepositAddress(Asset.ETH);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.ETH)).isSameAs(VENDOR_DOWN);
    then(handler).should().reserve(ETH_COMMAND);
    then(handler).should().release(reserved);
    then(handler).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldReleaseTheSlotWhenTheFillRollsBack() {
    // given
    var reserved = reservedSlot(Asset.ETH, SOME_EXCHANGE_ID);
    var duplicate = new IllegalStateException("duplicate address");
    given(handler.reserve(ETH_COMMAND)).willReturn(new Claimed(reserved));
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
    given(handler.reserve(ETH_COMMAND)).willReturn(new Claimed(reserved));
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
    given(handler.reserve(ETH_COMMAND)).willReturn(new Claimed(lost), new Assigned(held));
    given(wallet.issueDepositAddress(Asset.ETH)).willReturn(SOME_ETH_ADDRESS);
    given(handler.fillIn(lost, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(pools.poolOf(Asset.ETH)).willReturn(FULL_ETH_POOL);

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(held);
    then(handler).should(times(2)).reserve(ETH_COMMAND);
  }

  @Test
  void shouldWaitWithoutAskingTheVendorWhileAnotherRequestHoldsTheReservation() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    var inProgress = new InProgress(ASSIGNED_AT.plus(CLAIM));
    given(handler.reserve(ETH_COMMAND)).willReturn(inProgress, inProgress, new Assigned(held));
    given(pools.poolOf(Asset.ETH)).willReturn(FULL_ETH_POOL);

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
      .given(handler).reserve(BTC_COMMAND);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.BTC)).isInstanceOf(IdempotencyException.class);
    then(handler).should(times(2)).reserve(BTC_COMMAND);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldStopWaitingAfterTheLongestWait() {
    // given
    var clock = mock(Clock.class);
    var start = ASSIGNED_AT;
    given(clock.instant()).willReturn(start, start.plus(SOME_TIMINGS.longestWait()),
      start.plus(SOME_TIMINGS.longestWait()).plusMillis(1));
    service = new DepositAddressService(handler, wallet, pause, SOME_TIMINGS, clock, pools, LOW_LEVELS);
    given(handler.reserve(ETH_COMMAND)).willReturn(new InProgress(start.plus(CLAIM)));

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.ETH))
      .isInstanceOf(DepositAddressWaitException.class)
      .hasMessage("Gave up waiting for the ETH Deposit Address of Exchange %s after %s"
        .formatted(SOME_EXCHANGE_ID, SOME_TIMINGS.longestWait()));
    then(pause).should(times(1)).pause(POLL_INTERVAL);
  }

  @Nested
  class WhenThePoolRunsLow {

    @Test
    void shouldLogAnErrorWhenTheAssignmentLeavesThePoolBelowItsLevel(CapturedOutput output) {
      // given
      var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
      given(handler.reserve(ETH_COMMAND)).willReturn(new Assigned(held));
      given(pools.poolOf(Asset.ETH)).willReturn(new DepositAddressPool(Asset.ETH, 3, 1));

      // when
      var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

      // then
      assertThat(actual).isEqualTo(held);
      assertThat(output.getOut()).contains("ERROR").contains(
        "Deposit Address pool low exchangeId=%s asset=ETH remaining=1 lowLevel=2".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldNotAlertAtTheLevel(CapturedOutput output) {
      // given
      given(handler.reserve(ETH_COMMAND)).willReturn(new Assigned(heldAddress(Asset.ETH, SOME_ETH_ADDRESS,
        SOME_EXCHANGE_ID)));
      given(pools.poolOf(Asset.ETH)).willReturn(new DepositAddressPool(Asset.ETH, 3, 2));

      // when
      service.assign(SOME_EXCHANGE_ID, Asset.ETH);

      // then
      assertThat(output.getOut()).doesNotContain("Deposit Address pool low");
    }

    @Test
    void shouldNeverAlertForALevelOfZero(CapturedOutput output) {
      // given
      given(handler.reserve(BTC_COMMAND)).willReturn(new Assigned(heldAddress(Asset.BTC, SOME_ETH_ADDRESS,
        SOME_EXCHANGE_ID)));
      given(pools.poolOf(Asset.BTC)).willReturn(new DepositAddressPool(Asset.BTC, 2, 0));

      // when
      service.assign(SOME_EXCHANGE_ID, Asset.BTC);

      // then
      assertThat(output.getOut()).doesNotContain("Deposit Address pool low");
    }

    @Test
    void shouldAssignWhenThePoolCannotBeRead(CapturedOutput output) {
      // given
      var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
      given(handler.reserve(ETH_COMMAND)).willReturn(new Assigned(held));
      given(pools.poolOf(Asset.ETH)).willThrow(new IllegalStateException("database down"));

      // when
      var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

      // then
      assertThat(actual).isEqualTo(held);
      assertThat(output.getOut()).contains("Could not read the Deposit Address pool after an assignment")
        .doesNotContain("Deposit Address pool low");
    }

    @Test
    void shouldNotReadThePoolWhenTheAssignmentFails() {
      // given
      willThrow(DepositAddressPoolEmptyException.forAsset(Asset.BTC)).given(handler).reserve(BTC_COMMAND);

      // when / then
      assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.BTC))
        .isInstanceOf(DepositAddressPoolEmptyException.class);
      then(pools).shouldHaveNoInteractions();
    }
  }
}

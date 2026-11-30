package com.cryptoswap.custody.domain.depositaddress;

import static com.cryptoswap.custody.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGNED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGN_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_CAPACITIES;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AssignDepositAddressHandlerTest {

  @Mock
  private DepositAddressRepository repository;

  private AssignDepositAddressHandler handler;

  @BeforeEach
  void setUp() {
    handler = new AssignDepositAddressHandler(repository, SOME_CAPACITIES, ASSIGN_CLOCK);
  }

  @Test
  void shouldReturnTheAddressAnExchangeAlreadyHolds() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when
    var actual = handler.assignFromPool(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).contains(held);
    then(repository).should(never()).lockPool(Asset.ETH);
  }

  @Test
  void shouldReturnTheAddressAssignedWhileWaitingForThePool() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty(), Optional.of(held));

    // when
    var actual = handler.assignFromPool(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).contains(held);
    then(repository).should().lockPool(Asset.ETH);
    then(repository).should(never()).findFree(Asset.ETH);
  }

  @Test
  void shouldRefuseAnExchangeThatHoldsAnotherAsset() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when / then
    assertThatThrownBy(() -> handler.assignFromPool(SOME_EXCHANGE_ID, Asset.BTC))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("Exchange %s already holds a Deposit Address for ETH; it cannot be given one for BTC"
        .formatted(SOME_EXCHANGE_ID));
  }

  @Test
  void shouldRefuseAnExchangeThatWasGivenAnotherAssetWhileWaiting() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty(), Optional.of(held));

    // when / then
    assertThatThrownBy(() -> handler.assignFromPool(SOME_EXCHANGE_ID, Asset.USDT_ERC20))
      .isInstanceOf(IdempotencyException.class);
    then(repository).should(never()).save(any());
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
    handler.assignFromPool(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    var order = inOrder(repository);
    then(repository).should(order).lockPool(Asset.ETH);
    then(repository).should(order).save(expected);
  }

  @Test
  void shouldStampTheAssignmentWithTheClock() {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    var free = freeAddress(Asset.ETH, OTHER_ETH_ADDRESS);
    given(repository.findFree(Asset.ETH)).willReturn(Optional.of(free));
    given(repository.save(free.assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK)))
      .willAnswer(invocation -> invocation.getArgument(0));

    // when
    var actual = handler.assignFromPool(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).get().extracting(DepositAddress::assignedAt).isEqualTo(ASSIGNED_AT);
  }

  @Test
  void shouldAskForAGrowingPoolWhileItIsBelowCapacity() {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.empty());
    given(repository.countIssued(Asset.BTC)).willReturn(1L);

    // when
    var actual = handler.assignFromPool(SOME_EXCHANGE_ID, Asset.BTC);

    // then
    assertThat(actual).isEmpty();
    then(repository).should(never()).save(any());
  }

  @Test
  void shouldRefuseWhenThePoolIsFull() {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.empty());
    given(repository.countIssued(Asset.BTC)).willReturn(2L);

    // when / then
    assertThatThrownBy(() -> handler.assignFromPool(SOME_EXCHANGE_ID, Asset.BTC))
      .isInstanceOf(DepositAddressPoolEmptyException.class)
      .hasMessage("The BTC Deposit Address pool is empty");
  }

  @Test
  void shouldAddAnIssuedAddressToThePoolAndAssignIt() {
    // given
    var added = freeAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS);
    given(repository.countIssued(Asset.BTC)).willReturn(1L);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.of(added));
    var expectedNew = DepositAddress.createNew(Asset.BTC, SOME_BTC_BECH32_ADDRESS, ASSIGN_CLOCK);

    // when
    handler.addToPoolAndAssign(SOME_EXCHANGE_ID, Asset.BTC, SOME_BTC_BECH32_ADDRESS);

    // then
    var order = inOrder(repository);
    then(repository).should(order).lockPool(Asset.BTC);
    then(repository).should(order).save(argThatIsEqualIgnoringTimestampsAnd(expectedNew, "id"));
    then(repository).should(order).save(added.assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK));
  }

  @Test
  void shouldKeepAnIssuedAddressFreeWhenTheExchangeWasGivenOneMeanwhile() {
    // given
    var held = heldAddress(Asset.BTC, SOME_BTC_LEGACY_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.countIssued(Asset.BTC)).willReturn(1L);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    var expectedNew = DepositAddress.createNew(Asset.BTC, SOME_BTC_BECH32_ADDRESS, ASSIGN_CLOCK);

    // when
    var actual = handler.addToPoolAndAssign(SOME_EXCHANGE_ID, Asset.BTC, SOME_BTC_BECH32_ADDRESS);

    // then
    assertThat(actual).isEqualTo(held);
    then(repository).should().save(argThatIsEqualIgnoringTimestampsAnd(expectedNew, "id"));
    then(repository).should(never()).findFree(Asset.BTC);
  }

  @Test
  void shouldNotRecordAnIssuedAddressOnceThePoolFilledMeanwhile() {
    // given
    var free = freeAddress(Asset.BTC, SOME_BTC_LEGACY_ADDRESS);
    given(repository.countIssued(Asset.BTC)).willReturn(2L);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.of(free));
    var expected = free.assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK);

    // when
    handler.addToPoolAndAssign(SOME_EXCHANGE_ID, Asset.BTC, SOME_BTC_BECH32_ADDRESS);

    // then
    then(repository).should(times(1)).save(any());
    then(repository).should().save(expected);
  }

  @Test
  void shouldRefuseWhenThePoolFilledMeanwhileAndNoAddressIsFree() {
    // given
    given(repository.countIssued(Asset.BTC)).willReturn(2L);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handler.addToPoolAndAssign(SOME_EXCHANGE_ID, Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(DepositAddressPoolEmptyException.class);
    then(repository).should(never()).save(any());
  }

  @Test
  void shouldRefuseAnAddedAddressForAnExchangeThatHoldsAnotherAsset() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.countIssued(Asset.BTC)).willReturn(0L);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when / then
    assertThatThrownBy(() -> handler.addToPoolAndAssign(SOME_EXCHANGE_ID, Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(IdempotencyException.class);
  }

  @Test
  void shouldReturnTheAddressAConcurrentRequestGave() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when
    var actual = handler.heldBy(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(held);
  }

  @Test
  void shouldRefuseWhenAConcurrentRequestGaveAnotherAsset() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when / then
    assertThatThrownBy(() -> handler.heldBy(SOME_EXCHANGE_ID, Asset.BTC)).isInstanceOf(IdempotencyException.class);
  }

  @Test
  void shouldFailWhenNoConcurrentRequestGaveAnAddress() {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handler.heldBy(SOME_EXCHANGE_ID, Asset.ETH))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Exchange %s holds no Deposit Address".formatted(SOME_EXCHANGE_ID));
  }
}

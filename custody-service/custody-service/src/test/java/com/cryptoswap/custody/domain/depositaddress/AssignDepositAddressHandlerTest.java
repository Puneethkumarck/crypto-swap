package com.cryptoswap.custody.domain.depositaddress;

import static com.cryptoswap.custody.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGNED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGN_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_CAPACITIES;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.DepositAddress;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.wallet.Wallet;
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

  @Mock
  private Wallet wallet;

  private AssignDepositAddressHandler handler;

  @BeforeEach
  void setUp() {
    handler = new AssignDepositAddressHandler(repository, wallet, SOME_CAPACITIES, ASSIGN_CLOCK);
  }

  @Test
  void shouldReturnTheAddressAnExchangeAlreadyHolds() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when
    var actual = handler.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(held);
    then(repository).should(never()).lockPool(Asset.ETH);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldReturnTheAddressAssignedWhileWaitingForThePool() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty(), Optional.of(held));

    // when
    var actual = handler.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(held);
    then(repository).should().lockPool(Asset.ETH);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeThatHoldsAnotherAsset() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when / then
    assertThatThrownBy(() -> handler.assign(SOME_EXCHANGE_ID, Asset.BTC))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("Exchange %s already holds a Deposit Address for ETH; it cannot be given one for BTC"
        .formatted(SOME_EXCHANGE_ID));
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeThatWasGivenAnotherAssetWhileWaiting() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty(), Optional.of(held));

    // when / then
    assertThatThrownBy(() -> handler.assign(SOME_EXCHANGE_ID, Asset.USDT_ERC20))
      .isInstanceOf(IdempotencyException.class);
    then(repository).should(never()).save(held);
  }

  @Test
  void shouldAssignAFreeAddressUnderThePoolLock() {
    // given
    var free = freeAddress(Asset.ETH, SOME_ETH_ADDRESS);
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.ETH)).willReturn(Optional.of(free));
    var expected = free.assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK);

    // when
    handler.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    var order = inOrder(repository);
    then(repository).should(order).lockPool(Asset.ETH);
    then(repository).should(order).save(expected);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldIssueANewAddressWhileThePoolIsBelowCapacity() {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.empty());
    given(repository.countIssued(Asset.BTC)).willReturn(1L);
    given(wallet.issueDepositAddress(Asset.BTC)).willReturn(SOME_BTC_BECH32_ADDRESS);
    var expected = DepositAddress.issue(Asset.BTC, SOME_BTC_BECH32_ADDRESS, ASSIGN_CLOCK)
      .assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK);

    // when
    handler.assign(SOME_EXCHANGE_ID, Asset.BTC);

    // then
    then(repository).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id"));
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
    var actual = handler.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual.assignedAt()).isEqualTo(ASSIGNED_AT);
  }

  @Test
  void shouldRefuseWhenThePoolIsFullWithoutAskingTheVendor() {
    // given
    given(repository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    given(repository.findFree(Asset.BTC)).willReturn(Optional.empty());
    given(repository.countIssued(Asset.BTC)).willReturn(2L);

    // when / then
    assertThatThrownBy(() -> handler.assign(SOME_EXCHANGE_ID, Asset.BTC))
      .isInstanceOf(DepositAddressPoolEmptyException.class)
      .hasMessage("The BTC Deposit Address pool is empty");
    then(wallet).shouldHaveNoInteractions();
  }
}

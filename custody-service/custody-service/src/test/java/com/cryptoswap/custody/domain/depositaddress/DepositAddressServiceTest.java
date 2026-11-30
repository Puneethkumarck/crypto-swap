package com.cryptoswap.custody.domain.depositaddress;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositAddressServiceTest {

  private static final ExchangeHoldsDepositAddressException CONCURRENT_ASSIGNMENT = ExchangeHoldsDepositAddressException
    .of(SOME_EXCHANGE_ID, new IllegalStateException("duplicate"));

  @Mock
  private AssignDepositAddressHandler handler;

  @Mock
  private Wallet wallet;

  private DepositAddressService service;

  @BeforeEach
  void setUp() {
    service = new DepositAddressService(handler, wallet);
  }

  @Test
  void shouldAnswerFromThePoolWithoutAskingTheVendor() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(handler.assignFromPool(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(Optional.of(held));

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(held);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldAskTheVendorBetweenTheTwoTransactionalSteps() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    given(handler.assignFromPool(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(Optional.empty());
    given(wallet.issueDepositAddress(Asset.ETH)).willReturn(SOME_ETH_ADDRESS);
    given(handler.addToPoolAndAssign(SOME_EXCHANGE_ID, Asset.ETH, SOME_ETH_ADDRESS)).willReturn(held);

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(held);
    var order = inOrder(handler, wallet);
    then(handler).should(order).assignFromPool(SOME_EXCHANGE_ID, Asset.ETH);
    then(wallet).should(order).issueDepositAddress(Asset.ETH);
    then(handler).should(order).addToPoolAndAssign(SOME_EXCHANGE_ID, Asset.ETH, SOME_ETH_ADDRESS);
  }

  @Test
  void shouldNotAskTheVendorWhenThePoolIsEmpty() {
    // given
    willThrow(DepositAddressPoolEmptyException.forAsset(Asset.BTC)).given(handler)
      .assignFromPool(SOME_EXCHANGE_ID, Asset.BTC);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.BTC))
      .isInstanceOf(DepositAddressPoolEmptyException.class);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldReplayAnAssignmentAConcurrentRequestCommittedFirst() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    willThrow(CONCURRENT_ASSIGNMENT).given(handler).assignFromPool(SOME_EXCHANGE_ID, Asset.ETH);
    given(handler.heldBy(SOME_EXCHANGE_ID, Asset.ETH)).willReturn(held);

    // when
    var actual = service.assign(SOME_EXCHANGE_ID, Asset.ETH);

    // then
    assertThat(actual).isEqualTo(held);
  }

  @Test
  void shouldRefuseWhenAConcurrentRequestForAnotherAssetCommittedFirst() {
    // given
    given(handler.assignFromPool(SOME_EXCHANGE_ID, Asset.BTC)).willReturn(Optional.empty());
    given(wallet.issueDepositAddress(Asset.BTC)).willReturn("bc1qnew");
    willThrow(CONCURRENT_ASSIGNMENT).given(handler).addToPoolAndAssign(SOME_EXCHANGE_ID, Asset.BTC, "bc1qnew");
    willThrow(IdempotencyException.exchangeHoldsAnotherAsset(SOME_EXCHANGE_ID, Asset.ETH, Asset.BTC)).given(handler)
      .heldBy(SOME_EXCHANGE_ID, Asset.BTC);

    // when / then
    assertThatThrownBy(() -> service.assign(SOME_EXCHANGE_ID, Asset.BTC)).isInstanceOf(IdempotencyException.class);
  }
}

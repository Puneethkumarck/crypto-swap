package com.cryptoswap.custody.domain.deposit;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.FIRST_SEEN_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.credit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.deposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositCommandHandlerTest {

  @Mock
  private DepositRepository deposits;

  @Mock
  private DepositAddressRepository depositAddresses;

  @Mock
  private EventPublisher<DepositNotified> publisher;

  private DepositCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new DepositCommandHandler(deposits, depositAddresses, publisher, CONFIRM_CLOCK);
  }

  @Test
  void shouldPublishADepositFirstSeenWithTheExchangeThatHoldsItsAddress() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS))
      .willReturn(Optional.of(heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID)));
    given(deposits.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    var actual = handler.record(deposit(0, credit));

    // then
    var expected = new DepositNotified(SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 0,
      eth("0.5"), CONFIRM_CLOCK.instant());
    assertThat(actual).containsExactly(expected);
    var order = inOrder(depositAddresses, deposits, publisher);
    order.verify(depositAddresses).lockPool(Asset.ETH);
    order.verify(deposits).findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS);
    order.verify(deposits).save(any());
    order.verify(publisher).publish(expected);
  }

  @Test
  void shouldPublishADepositToAnAddressNoExchangeHoldsWithoutAnExchange() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS))
      .willReturn(Optional.of(freeAddress(Asset.ETH, SOME_ETH_ADDRESS)));
    given(deposits.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    var actual = handler.record(deposit(0, credit));

    // then
    assertThat(actual).singleElement().satisfies(event -> {
      assertThat(event.exchangeId()).isNull();
      assertThat(event.key()).isEqualTo(SOME_ETH_ADDRESS);
    });
  }

  @Test
  void shouldPublishADepositToAnAddressOutsideThePoolWithoutAnExchange() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(deposits.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    var actual = handler.record(deposit(0, credit));

    // then
    assertThat(actual).singleElement().extracting(DepositNotified::exchangeId).isNull();
  }

  @Test
  void shouldPublishAgainWithTheFirstExchangeWhenConfirmationsRise() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.of(seen));
    given(deposits.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    var actual = handler.record(deposit(3, credit));

    // then
    var expected = new DepositNotified(SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 3,
      eth("0.5"), FIRST_SEEN_AT);
    assertThat(actual).containsExactly(expected);
    then(publisher).should().publish(expected);
    then(depositAddresses).should(never()).findByAddress(any());
  }

  @Test
  void shouldPublishNothingWhenConfirmationsDoNotRise() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 3);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.of(seen));

    // when
    var actual = handler.record(deposit(3, credit));

    // then
    assertThat(actual).isEmpty();
    then(deposits).should(never()).save(any());
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldPublishOneDepositPerCreditedAddress() {
    // given
    var first = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var second = credit(OTHER_ETH_ADDRESS, eth("1.25"));
    given(deposits.findByTransferIdAndAddress(any(), any())).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS))
      .willReturn(Optional.of(heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID)));
    given(depositAddresses.findByAddress(OTHER_ETH_ADDRESS))
      .willReturn(Optional.of(heldAddress(Asset.ETH, OTHER_ETH_ADDRESS, OTHER_EXCHANGE_ID)));
    given(deposits.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    var actual = handler.record(deposit(0, first, second));

    // then
    assertThat(actual).extracting(DepositNotified::exchangeId, DepositNotified::depositAddress,
      DepositNotified::amount)
      .containsExactly(
        tuple(SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, eth("0.5")),
        tuple(OTHER_EXCHANGE_ID, OTHER_ETH_ADDRESS, eth("1.25")));
    then(depositAddresses).should().lockPool(Asset.ETH);
  }

  @Test
  void shouldLockEachCreditedAssetsPoolOnceInOneOrder() {
    // given
    var usdc = credit(SOME_ETH_ADDRESS, CryptoAmount.of("10", Asset.USDC_ERC20));
    var ether = credit(OTHER_ETH_ADDRESS, eth("1"));
    given(deposits.findByTransferIdAndAddress(any(), any())).willReturn(Optional.of(seenDeposit(SOME_ETH_ADDRESS,
      eth("1"), null, 5)));

    // when
    handler.record(deposit(1, usdc, ether, credit(SOME_ETH_ADDRESS, CryptoAmount.of("2", Asset.USDC_ERC20))));

    // then
    var order = inOrder(depositAddresses);
    order.verify(depositAddresses).lockPool(Asset.ETH);
    order.verify(depositAddresses).lockPool(Asset.USDC_ERC20);
    order.verifyNoMoreInteractions();
  }

  @Test
  void shouldRecordNothingForATransferThatIsNotADeposit() {
    // given
    var outgoing = new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 1, false, true,
      List.of(credit(SOME_ETH_ADDRESS, eth("1"))));

    // when
    var actual = handler.record(outgoing);

    // then
    assertThat(actual).isEmpty();
    then(deposits).shouldHaveNoInteractions();
    then(depositAddresses).shouldHaveNoInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldSaveTheDepositItPublishes() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(deposits.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.record(deposit(0, credit));

    // then
    then(deposits).should().save(argThat((Deposit saved) -> saved.confirmations() == 0
      && saved.address().equals(SOME_ETH_ADDRESS) && saved.exchangeId() == null));
  }
}

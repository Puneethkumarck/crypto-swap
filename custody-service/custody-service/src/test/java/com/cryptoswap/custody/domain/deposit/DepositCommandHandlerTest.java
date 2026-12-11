package com.cryptoswap.custody.domain.deposit;

import static com.cryptoswap.custody.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.FIRST_SEEN_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.credit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.deposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.droppedDeposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.droppedTransfer;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.TEST_THRESHOLDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer.ReceiveState;
import com.cryptoswap.custody.domain.deposit.model.events.DepositDropped;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import java.util.List;
import java.util.Locale;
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

  @Mock
  private EventPublisher<DepositDropped> droppedPublisher;

  private DepositCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new DepositCommandHandler(deposits, depositAddresses, publisher, droppedPublisher, TEST_THRESHOLDS,
      CONFIRM_CLOCK);
  }

  @Test
  void shouldPublishADepositFirstSeenWithTheExchangeThatHoldsItsAddress() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var expectedDeposit = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0, CONFIRM_CLOCK);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS))
      .willReturn(Optional.of(heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID)));
    given(deposits.save(argThatIsEqualIgnoringTimestampsAnd(expectedDeposit, "id", "publicId")))
      .willReturn(expectedDeposit);

    // when
    var actual = handler.record(deposit(0, credit));

    // then
    var expected = new DepositNotified(actual.getFirst().publicId(), SOME_EXCHANGE_ID, SOME_ETH_ADDRESS,
      SOME_TRANSFER_ID, SOME_TX_HASH, 0, eth("0.5"), CONFIRMED_AT);
    assertThat(actual).containsExactly(expected);
    var order = inOrder(depositAddresses, deposits, publisher);
    then(depositAddresses).should(order).lockPool(Asset.ETH);
    then(deposits).should(order).findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS);
    then(deposits).should(order).save(argThatIsEqualIgnoringTimestampsAnd(expectedDeposit, "id", "publicId"));
    then(publisher).should(order).publish(expected);
  }

  @Test
  void shouldNameTheAddressAsThePoolSpellsIt() {
    // given
    var reported = SOME_ETH_ADDRESS.toLowerCase(Locale.ROOT);
    var expectedDeposit = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0, CONFIRM_CLOCK);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, reported)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(reported))
      .willReturn(Optional.of(heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID)));
    given(deposits.save(argThatIsEqualIgnoringTimestampsAnd(expectedDeposit, "id", "publicId")))
      .willReturn(expectedDeposit);

    // when
    var actual = handler.record(deposit(0, credit(reported, eth("0.5"))));

    // then
    assertThat(actual).usingRecursiveFieldByFieldElementComparatorIgnoringFields("publicId")
      .containsExactly(expectedDeposit.notified());
  }

  @Test
  void shouldPublishADepositToAnAddressNoExchangeHoldsWithoutAnExchange() {
    // given
    var expectedDeposit = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 0, CONFIRM_CLOCK);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS))
      .willReturn(Optional.of(freeAddress(Asset.ETH, SOME_ETH_ADDRESS)));
    given(deposits.save(argThatIsEqualIgnoringTimestampsAnd(expectedDeposit, "id", "publicId")))
      .willReturn(expectedDeposit);

    // when
    var actual = handler.record(deposit(0, credit(SOME_ETH_ADDRESS, eth("0.5"))));

    // then
    var expected = new DepositNotified(actual.getFirst().publicId(), null, SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, 0, eth("0.5"), CONFIRMED_AT);
    assertThat(actual).containsExactly(expected);
    then(publisher).should().publish(expected);
  }

  @Test
  void shouldPublishADepositToAnAddressOutsideThePoolWithoutAnExchange() {
    // given
    var expectedDeposit = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 0, CONFIRM_CLOCK);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(deposits.save(argThatIsEqualIgnoringTimestampsAnd(expectedDeposit, "id", "publicId")))
      .willReturn(expectedDeposit);

    // when
    var actual = handler.record(deposit(0, credit(SOME_ETH_ADDRESS, eth("0.5"))));

    // then
    assertThat(actual).usingRecursiveFieldByFieldElementComparatorIgnoringFields("publicId")
      .containsExactly(expectedDeposit.notified());
  }

  @Test
  void shouldPublishAgainWithTheFirstExchangeWhenConfirmationsRise() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0);
    var further = seen.confirmedFurther(deposit(3, credit), credit, CONFIRM_CLOCK).orElseThrow().deposit();
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.of(seen));
    given(deposits.save(further)).willReturn(further);

    // when
    var actual = handler.record(deposit(3, credit));

    // then
    var expected = new DepositNotified(seen.publicId(), SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, 3, eth("0.5"), FIRST_SEEN_AT);
    assertThat(actual).containsExactly(expected);
    then(publisher).should().publish(expected);
    then(depositAddresses).should().lockPool(Asset.ETH);
    then(depositAddresses).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldPublishNothingWhenConfirmationsDoNotRise() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 3);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.of(seen));

    // when
    var actual = handler.record(deposit(3, credit(SOME_ETH_ADDRESS, eth("0.5"))));

    // then
    assertThat(actual).isEmpty();
    then(deposits).should().findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS);
    then(deposits).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldPublishOneDepositPerCreditedAddress() {
    // given
    var first = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0, CONFIRM_CLOCK);
    var second = seenDeposit(OTHER_ETH_ADDRESS, eth("1.25"), OTHER_EXCHANGE_ID, 0, CONFIRM_CLOCK);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.empty());
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, OTHER_ETH_ADDRESS)).willReturn(Optional.empty());
    given(depositAddresses.findByAddress(SOME_ETH_ADDRESS))
      .willReturn(Optional.of(heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID)));
    given(depositAddresses.findByAddress(OTHER_ETH_ADDRESS))
      .willReturn(Optional.of(heldAddress(Asset.ETH, OTHER_ETH_ADDRESS, OTHER_EXCHANGE_ID)));
    given(deposits.save(argThatIsEqualIgnoringTimestampsAnd(first, "id", "publicId"))).willReturn(first);
    given(deposits.save(argThatIsEqualIgnoringTimestampsAnd(second, "id", "publicId"))).willReturn(second);

    // when
    var actual = handler.record(deposit(0, credit(SOME_ETH_ADDRESS, eth("0.5")),
      credit(OTHER_ETH_ADDRESS, eth("1.25"))));

    // then
    assertThat(actual).usingRecursiveFieldByFieldElementComparatorIgnoringFields("publicId")
      .containsExactly(first.notified(), second.notified());
    then(depositAddresses).should().lockPool(Asset.ETH);
  }

  @Test
  void shouldLockEachCreditedAssetsPoolOnceInOneOrder() {
    // given
    var known = seenDeposit(SOME_ETH_ADDRESS, eth("1"), null, 5);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.of(known));
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, OTHER_ETH_ADDRESS)).willReturn(Optional.of(known));

    // when
    handler.record(deposit(1, credit(SOME_ETH_ADDRESS, CryptoAmount.of("10", Asset.USDC_ERC20)),
      credit(OTHER_ETH_ADDRESS, eth("1")), credit(SOME_ETH_ADDRESS, CryptoAmount.of("2", Asset.USDC_ERC20))));

    // then
    var order = inOrder(depositAddresses);
    then(depositAddresses).should(order).lockPool(Asset.ETH);
    then(depositAddresses).should(order).lockPool(Asset.USDC_ERC20);
    then(depositAddresses).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRecordNothingForATransferThatIsNotADeposit() {
    // given
    var outgoing = new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 1, false, ReceiveState.LIVE,
      "confirmed", List.of(credit(SOME_ETH_ADDRESS, eth("1"))));

    // when
    var actual = handler.record(outgoing);

    // then
    assertThat(actual).isEmpty();
    then(deposits).shouldHaveNoInteractions();
    then(depositAddresses).shouldHaveNoInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldDropEachNotifiedDepositOfATransferTheVendorReportsDropped() {
    // given
    var first = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 3);
    var second = seenDeposit(OTHER_ETH_ADDRESS, CryptoAmount.of("10", Asset.USDC_ERC20), null, 3);
    var firstDropped = first.drop(droppedTransfer(), CONFIRM_CLOCK);
    var secondDropped = second.drop(droppedTransfer(), CONFIRM_CLOCK);
    given(deposits.findByTransferId(SOME_TRANSFER_ID)).willReturn(List.of(first, second));
    given(deposits.save(firstDropped.deposit())).willReturn(firstDropped.deposit());
    given(deposits.save(secondDropped.deposit())).willReturn(secondDropped.deposit());

    // when
    var actual = handler.record(droppedTransfer());

    // then
    assertThat(actual).containsExactly(firstDropped.event(), secondDropped.event());
    var order = inOrder(depositAddresses, deposits, droppedPublisher);
    then(depositAddresses).should(order).lockPool(Asset.BTC);
    then(depositAddresses).should(order).lockPool(Asset.ETH);
    then(depositAddresses).should(order).lockPool(Asset.USDT_ERC20);
    then(depositAddresses).should(order).lockPool(Asset.USDC_ERC20);
    then(deposits).should(order).findByTransferId(SOME_TRANSFER_ID);
    then(deposits).should(order).save(firstDropped.deposit());
    then(droppedPublisher).should(order).publish((DepositDropped) firstDropped.event());
    then(deposits).should(order).save(secondDropped.deposit());
    then(droppedPublisher).should(order).publish((DepositDropped) secondDropped.event());
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldPublishNothingForADepositAlreadyDropped() {
    // given
    var dropped = droppedDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID);
    given(deposits.findByTransferId(SOME_TRANSFER_ID)).willReturn(List.of(dropped));

    // when
    var actual = handler.record(droppedTransfer());

    // then
    assertThat(actual).isEmpty();
    then(deposits).should().findByTransferId(SOME_TRANSFER_ID);
    then(deposits).shouldHaveNoMoreInteractions();
    then(droppedPublisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldPublishNothingForADroppedTransferThatWasNeverADeposit() {
    // given
    given(deposits.findByTransferId(SOME_TRANSFER_ID)).willReturn(List.of());

    // when
    var actual = handler.record(droppedTransfer());

    // then
    assertThat(actual).isEmpty();
    var order = inOrder(depositAddresses, deposits);
    for (var asset : Asset.values()) {
      then(depositAddresses).should(order).lockPool(asset);
    }
    then(deposits).should(order).findByTransferId(SOME_TRANSFER_ID);
    then(droppedPublisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldPublishNothingWhenADroppedDepositIsReportedLiveAgain() {
    // given
    var dropped = droppedDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID);
    given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.of(dropped));

    // when
    var actual = handler.record(deposit(12, credit(SOME_ETH_ADDRESS, eth("0.5"))));

    // then
    assertThat(actual).isEmpty();
    then(deposits).should().findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS);
    then(deposits).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldRecordNothingForATransferNeitherLiveNorDropped() {
    // given
    var other = new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 0, true, ReceiveState.OTHER, "rejected",
      List.of());

    // when
    var actual = handler.record(other);

    // then
    assertThat(actual).isEmpty();
    then(deposits).shouldHaveNoInteractions();
    then(depositAddresses).shouldHaveNoInteractions();
  }
}

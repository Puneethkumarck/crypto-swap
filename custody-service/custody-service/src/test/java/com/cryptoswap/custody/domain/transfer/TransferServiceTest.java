package com.cryptoswap.custody.domain.transfer;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SENT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

import com.cryptoswap.custody.domain.address.AddressRefusalReason;
import com.cryptoswap.custody.domain.address.AddressValidation;
import com.cryptoswap.custody.domain.address.AddressValidator;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.exceptions.DepositReturnedException;
import com.cryptoswap.custody.domain.exceptions.TransferUnconfirmedException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.transfer.TransferCommandHandler.RecordedTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.wallet.Wallet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

  private static final String RETURN_DESTINATION = VENUE_ADDRESS;

  @Mock
  private TransferCommandHandler commandHandler;

  @Mock
  private Wallet wallet;

  @Mock
  private AddressValidator addressValidator;

  @Mock
  private DepositRepository deposits;

  @Mock
  private TransferRepository transfers;

  @InjectMocks
  private TransferService service;

  @Nested
  class WhenTheRequestIsNew {

    @Test
    void shouldSendItAndCompleteItWithTheSend() {
      // given
      var transfer = recordedNew(SWEEP_REQUEST);
      givenValid(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().complete(transfer.publicId(), SOME_SENT);
      then(wallet).should(never()).findSent(transfer.order());
    }

    @Test
    void shouldFailItWhenTheVendorRefusesTheSend() {
      // given
      var transfer = recordedNew(SWEEP_REQUEST);
      givenValid(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Refused(SOME_REFUSAL));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().fail(transfer.publicId(), SOME_REFUSAL);
    }

    @Test
    void shouldFailItWithoutSendingWhenTheDestinationIsNotValid() {
      // given
      var transfer = recordedNew(SWEEP_REQUEST);
      given(addressValidator.validate(Asset.ETH, VENUE_ADDRESS)).willReturn(AddressValidation.refused(Asset.ETH,
        VENUE_ADDRESS, AddressRefusalReason.NOT_VALID_ON_NETWORK, "Not valid."));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().fail(transfer.publicId(), "The destination address is not valid for ETH");
      then(wallet).shouldHaveNoInteractions();
    }

    @Test
    void shouldSendAMoveToTheHoldingWalletWithoutCheckingAnAddress() {
      // given
      var move = requestTransferBuilder().purpose(TransferPurpose.MOVE_TO_HOLDING).destinationAddress(null).build();
      var transfer = recordedNew(move);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(move);

      // then
      then(commandHandler).should().complete(transfer.publicId(), SOME_SENT);
      then(addressValidator).shouldHaveNoInteractions();
    }

    @Test
    void shouldLeaveItInFlightAndThrowWhenTheVendorIsUnavailable() {
      // given
      var transfer = recordedNew(SWEEP_REQUEST);
      givenValid(transfer);
      var failure = WalletServerException.whileSending(Asset.ETH, new IllegalStateException("down"));
      given(wallet.send(transfer.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(failure);
      then(commandHandler).should().unclaim(transfer.publicId());
      then(commandHandler).should(never()).fail(transfer.publicId(), SOME_REFUSAL);
    }

    @Test
    void shouldLeaveItInFlightAndThrowWhenTheVendorHasNotConfirmedTheSend() {
      // given
      var transfer = recordedNew(SWEEP_REQUEST);
      givenValid(transfer);
      var failure = TransferUnconfirmedException.of(transfer.publicId().toString(), "pending approval");
      given(wallet.send(transfer.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(failure);
      then(commandHandler).should().unclaim(transfer.publicId());
    }
  }

  @Nested
  class WhenAnEarlierDeliveryLeftItInFlight {

    @Test
    void shouldCompleteItFromTheSendTheVendorHoldsWithoutSendingAgain() {
      // given
      var transfer = recordedResumed(newTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.of(new VendorSend.Sent(SOME_SENT)));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().complete(transfer.publicId(), SOME_SENT);
      then(wallet).should(never()).send(transfer.order());
    }

    @Test
    void shouldFailItWhenTheVendorReportsTheSendFailed() {
      // given
      var transfer = recordedResumed(newTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.of(new VendorSend.Refused(SOME_REFUSAL)));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().fail(transfer.publicId(), SOME_REFUSAL);
      then(wallet).should(never()).send(transfer.order());
    }

    @Test
    void shouldLeaveItInFlightWhenTheVendorRefusesTheSendAgain() {
      // given
      var transfer = recordedResumed(newTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Refused(SOME_REFUSAL));

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: the vendor refused a send an earlier "
          .formatted(transfer.publicId()) + "attempt may have made: " + SOME_REFUSAL);
      then(commandHandler).should().unclaim(transfer.publicId());
      then(commandHandler).should(never()).fail(transfer.publicId(), SOME_REFUSAL);
    }

    @Test
    void shouldSendItOnceWhenTheVendorHasNoSendUnderItsKey() {
      // given
      var transfer = recordedResumed(newTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      var order = inOrder(wallet, commandHandler);
      order.verify(wallet).findSent(transfer.order());
      order.verify(wallet).send(transfer.order());
      order.verify(commandHandler).complete(transfer.publicId(), SOME_SENT);
    }
  }

  @Test
  void shouldDoNothingForARequestThatHasSettled() {
    // given
    var settled = completedTransfer(SWEEP_REQUEST);
    given(commandHandler.record(SWEEP_REQUEST)).willReturn(new RecordedTransfer(settled, true));

    // when
    service.handle(SWEEP_REQUEST);

    // then
    then(commandHandler).should().record(SWEEP_REQUEST);
    then(commandHandler).shouldHaveNoMoreInteractions();
    then(wallet).shouldHaveNoInteractions();
  }

  @Nested
  class WhenADepositIsReturned {

    private final RequestTransfer request = returnRequest(SOME_ETH_ADDRESS, RETURN_DESTINATION);

    @Test
    void shouldSendARecordedDepositNoExchangeHeld() {
      // given
      var transfer = recordedNew(request);
      givenValid(transfer);
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS))
        .willReturn(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 1)));
      var earlierFailed = failedTransfer(request);
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(transfer,
        earlierFailed));
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(request);

      // then
      var order = inOrder(commandHandler, wallet);
      order.verify(commandHandler).holdDeposit(transfer.publicId());
      order.verify(wallet).send(transfer.order());
      order.verify(commandHandler).complete(transfer.publicId(), SOME_SENT);
    }

    @Test
    void shouldFailWithoutSendingWhenAnotherReturnHeldTheDepositFirst() {
      // given
      var transfer = recordedNew(request);
      givenValid(transfer);
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS))
        .willReturn(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 1)));
      var winner = newTransfer(request);
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(transfer),
        List.of(winner, transfer));
      willThrow(DepositReturnedException.of(SOME_TRANSFER_ID, SOME_ETH_ADDRESS, new RuntimeException()))
        .given(commandHandler).holdDeposit(transfer.publicId());

      // when
      service.handle(request);

      // then
      then(commandHandler).should().fail(transfer.publicId(),
        "The deposit is returned by transfer " + winner.publicId());
      then(commandHandler).should(never()).unclaim(transfer.publicId());
      then(wallet).should(never()).send(transfer.order());
    }

    @Test
    void shouldLeaveTheReturnInFlightWhenTheReturnHoldingTheDepositIsNotFound() {
      // given
      var transfer = recordedNew(request);
      givenValid(transfer);
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS))
        .willReturn(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 1)));
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(transfer));
      var refusal = DepositReturnedException.of(SOME_TRANSFER_ID, SOME_ETH_ADDRESS, new RuntimeException());
      willThrow(refusal).given(commandHandler).holdDeposit(transfer.publicId());

      // when / then
      assertThatThrownBy(() -> service.handle(request)).isSameAs(refusal);
      then(commandHandler).should().unclaim(transfer.publicId());
      then(wallet).should(never()).send(transfer.order());
    }

    @Test
    void shouldFailWithoutSendingWhenAnotherReturnOfTheDepositWasSent() {
      // given
      var transfer = recordedNew(request);
      givenValid(transfer);
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS))
        .willReturn(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 1)));
      var earlier = completedTransfer(request);
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(earlier, transfer));

      // when
      service.handle(request);

      // then
      then(commandHandler).should().fail(transfer.publicId(),
        "The deposit is returned by transfer " + earlier.publicId());
      then(wallet).should(never()).send(transfer.order());
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.custody.domain.transfer.TransferServiceTest#mismatchedDeposits")
    void shouldFailWithoutSendingWhenTheDepositDoesNotMatch(Optional<Deposit> deposit, String reason) {
      // given
      var transfer = recordedNew(request);
      givenValid(transfer);
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(deposit);

      // when
      service.handle(request);

      // then
      then(commandHandler).should().fail(transfer.publicId(), reason);
      then(wallet).should(never()).send(transfer.order());
    }
  }

  static Stream<Arguments> mismatchedDeposits() {
    return Stream.of(
      Arguments.of(Optional.empty(), "No deposit %s to %s is recorded".formatted(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)),
      Arguments.of(Optional.of(seenDeposit(SOME_ETH_ADDRESS, CryptoAmount.of("0.5", Asset.USDT_ERC20), null, 1)),
        "The deposit is in USDT_ERC20, not ETH"),
      Arguments.of(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 1)),
        "The deposit was not made to this Exchange's Deposit Address"),
      Arguments.of(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.3"), null, 1)),
        "The amount 0.4 is more than the deposit of 0.3"));
  }

  private Transfer recordedNew(RequestTransfer request) {
    var transfer = newTransfer(request);
    given(commandHandler.record(request)).willReturn(new RecordedTransfer(transfer, false));
    return transfer;
  }

  private Transfer recordedResumed(Transfer transfer) {
    given(commandHandler.record(SWEEP_REQUEST)).willReturn(new RecordedTransfer(transfer, true));
    return transfer;
  }

  private void givenValid(Transfer transfer) {
    var destination = Objects.requireNonNull(transfer.destinationAddress());
    given(addressValidator.validate(transfer.asset(), destination))
      .willReturn(AddressValidation.valid(transfer.asset(), destination));
  }
}

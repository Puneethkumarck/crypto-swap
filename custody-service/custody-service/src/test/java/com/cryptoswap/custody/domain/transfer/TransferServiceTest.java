package com.cryptoswap.custody.domain.transfer;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.depositRecordedBefore176;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.droppedDeposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_DURATION;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_CONFIRMED;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SENT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.acceptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.attemptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.ETH_CONFIRMATIONS;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.TEST_THRESHOLDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;

import com.cryptoswap.custody.domain.address.AddressRefusalReason;
import com.cryptoswap.custody.domain.address.AddressValidation;
import com.cryptoswap.custody.domain.address.AddressValidator;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.exceptions.DepositReturnedException;
import com.cryptoswap.custody.domain.exceptions.SendNotTakenException;
import com.cryptoswap.custody.domain.exceptions.TransferUnconfirmedException;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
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
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

  private static final String RETURN_DESTINATION = VENUE_ADDRESS;
  private static final String APPROVAL_ID = "655686880765e37f";
  private static final String DEAD_SEND = "The custody vendor reports the send as failed";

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

  @Spy
  private ConfirmationThresholds thresholds = TEST_THRESHOLDS;

  @InjectMocks
  private TransferService service;

  @Nested
  class WhenNoSendWasAttempted {

    @Test
    void shouldRecordTheAttemptThenSendAndCompleteIt() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      var inOrder = inOrder(commandHandler, wallet);
      then(commandHandler).should(inOrder).recordSendAttempt(transfer);
      then(wallet).should(inOrder).send(transfer.order());
      then(commandHandler).should(inOrder).accept(attempted, SOME_SENT);
      then(wallet).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldFailItWhenTheVendorRefusesTheSend() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Refused(SOME_REFUSAL));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().fail(attempted, SOME_REFUSAL);
    }

    @Test
    void shouldFailItWhenTheVendorRefusesTheFirstSendOfAResumedTransfer() {
      // given
      var transfer = recorded(SWEEP_REQUEST,
        newTransfer(SWEEP_REQUEST).claim(CLAIM_ENDED_CLOCK, CLAIM_DURATION).transfer());
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Refused(SOME_REFUSAL));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(wallet).should().send(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
      then(commandHandler).should().fail(attempted, SOME_REFUSAL);
    }

    @Test
    void shouldFailItWhenTheVendorRefusesTheFirstSendUnderItsKey() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.RefusedUnderItsKey(SOME_REFUSAL));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().fail(attempted, SOME_REFUSAL);
    }

    @Test
    void shouldRecordThatTheVendorHoldsTheSendForAnApprovalAndLeaveItInFlight() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.AwaitingApproval(APPROVAL_ID));
      var awaiting = attempted.recordAwaitingApproval(APPROVAL_ID).transfer();
      given(commandHandler.recordAwaitingApproval(attempted, APPROVAL_ID)).willReturn(awaiting);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: the send awaits approval %s and is not sent "
          .formatted(transfer.publicId(), APPROVAL_ID) + "again");
      then(commandHandler).should().unclaim(awaiting, false);
    }

    @Test
    void shouldForgetTheAttemptWhenTheVendorDoesNotTakeTheFirstSend() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      var notTaken = SendNotTakenException.of(Asset.ETH, new IllegalStateException("refused"));
      given(wallet.send(transfer.order())).willThrow(notTaken);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(notTaken);
      then(commandHandler).should().unclaim(attempted, true);
    }

    @Test
    void shouldFailItWithoutSendingWhenTheDestinationIsNotValid() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      given(addressValidator.validate(Asset.ETH, VENUE_ADDRESS)).willReturn(AddressValidation.refused(Asset.ETH,
        VENUE_ADDRESS, AddressRefusalReason.NOT_VALID_ON_NETWORK, "Not valid."));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().fail(transfer, "The destination address is not valid for ETH");
      then(wallet).shouldHaveNoInteractions();
    }

    @Test
    void shouldSendAMoveToTheHoldingWalletWithoutCheckingAnAddress() {
      // given
      var move = requestTransferBuilder().purpose(TransferPurpose.MOVE_TO_HOLDING).destinationAddress(null).build();
      var transfer = recorded(move, newTransfer(move));
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(move);

      // then
      then(commandHandler).should().accept(attempted, SOME_SENT);
      then(addressValidator).shouldHaveNoInteractions();
    }

    @Test
    void shouldLeaveItInFlightAndGiveUpItsClaimWhenTheVendorIsUnavailable() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      var failure = WalletServerException.whileSending(Asset.ETH, new IllegalStateException("down"));
      given(wallet.send(transfer.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(failure);
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).should().recordSendAttempt(transfer);
      then(commandHandler).should().unclaim(attempted, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldLeaveItInFlightWithoutSendingWhenTheAddressChecksAnswerCannotBeUsed() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      var failure = WalletResponseException.unexpectedResponse("no isValid for ETH");
      given(addressValidator.validate(Asset.ETH, VENUE_ADDRESS)).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(failure);
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).should().unclaim(transfer, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
      then(wallet).shouldHaveNoInteractions();
    }

    @Test
    void shouldLeaveItInFlightWhenTheVendorHasNotConfirmedTheSend() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      var failure = TransferUnconfirmedException.of(transfer.publicId().toString(), "pending approval");
      given(wallet.send(transfer.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(failure);
      then(commandHandler).should().unclaim(attempted, false);
    }

    @Test
    void shouldKeepTheVendorsFailureWhenTheClaimCannotBeGivenUp() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      var failure = WalletServerException.whileSending(Asset.ETH, new IllegalStateException("down"));
      given(wallet.send(transfer.order())).willThrow(failure);
      var lost = new IllegalStateException("database lost");
      willThrow(lost).given(commandHandler).unclaim(attempted, false);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST))
        .isSameAs(failure)
        .satisfies(thrown -> assertThat(thrown.getSuppressed()).containsExactly(lost));
    }

    @Test
    void shouldGiveUpItsClaimWhenTheAttemptCannotBeRecorded() {
      // given
      var transfer = recorded(SWEEP_REQUEST, newTransfer(SWEEP_REQUEST));
      givenValid(transfer);
      var lost = new IllegalStateException("database lost");
      given(commandHandler.recordSendAttempt(transfer)).willThrow(lost);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(lost);
      then(commandHandler).should().unclaim(transfer, false);
      then(wallet).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenAnEarlierDeliveryAttemptedTheSend {

    @Test
    void shouldCompleteItFromTheSendTheVendorHoldsWithoutSendingAgain() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.of(new VendorSend.Sent(SOME_SENT)));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
      then(commandHandler).should().accept(transfer, SOME_SENT);
    }

    @Test
    void shouldFailItWhenTheVendorReportsTheSendMovedNoCoins() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.of(new VendorSend.MovedNoCoins(DEAD_SEND)));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
      then(commandHandler).should().fail(transfer, DEAD_SEND);
    }

    @Test
    void shouldLeaveItInFlightWithoutSendingWhenTheLookUpsAnswerCannotBeUsed() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      var failure = WalletResponseException.unexpectedResponse("no transfer that replaced a send of ETH");
      given(wallet.findSent(transfer.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(failure);
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).should().unclaim(transfer, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldLeaveItInFlightWithoutSendingWhenTheVendorRefusesTheLookUp() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      var failure = WalletClientException.whileFetchingTransfer(Asset.ETH, new IllegalStateException("404"));
      given(wallet.findSent(transfer.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(failure);
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).should().unclaim(transfer, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldFailItWhenTheVendorRefusesTheResendForAnotherReason() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Refused(SOME_REFUSAL));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().fail(attempted, SOME_REFUSAL);
    }

    @Test
    void shouldFailItWhenTheResendIsReportedAsMovingNoCoins() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.MovedNoCoins(DEAD_SEND));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(commandHandler).should().fail(attempted, DEAD_SEND);
    }

    @Test
    void shouldNeverSendAgainASendTheVendorHoldsForAnApproval() {
      // given
      var transfer = recorded(SWEEP_REQUEST,
        attemptedTransfer(SWEEP_REQUEST).recordAwaitingApproval(APPROVAL_ID).transfer());
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: the send awaits approval %s and is not sent "
          .formatted(transfer.publicId(), APPROVAL_ID) + "again");
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).should().unclaim(transfer, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldKeepTheEarlierAttemptWhenTheVendorDoesNotTakeTheResend() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      var notTaken = SendNotTakenException.of(Asset.ETH, new IllegalStateException("refused"));
      given(wallet.send(transfer.order())).willThrow(notTaken);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(notTaken);
      then(commandHandler).should().unclaim(attempted, false);
    }

    @Test
    void shouldLeaveItInFlightWhenTheVendorRefusesTheSendAgainUnderItsKey() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.RefusedUnderItsKey(SOME_REFUSAL));

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: the vendor refused a send an earlier "
          .formatted(transfer.publicId()) + "attempt may have made: " + SOME_REFUSAL);
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).should().recordSendAttempt(transfer);
      then(commandHandler).should().unclaim(attempted, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldSendItOnceWhenTheVendorHasNoSendUnderItsKey() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      var attempted = givenAttemptRecorded(transfer);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      var inOrder = inOrder(wallet, commandHandler);
      then(wallet).should(inOrder).findSent(transfer.order());
      then(commandHandler).should(inOrder).recordSendAttempt(transfer);
      then(wallet).should(inOrder).send(transfer.order());
      then(commandHandler).should(inOrder).accept(attempted, SOME_SENT);
    }

    @Test
    void shouldLeaveItInFlightWhenACheckHereRefusesItNow() {
      // given
      var transfer = recorded(SWEEP_REQUEST, attemptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      given(addressValidator.validate(Asset.ETH, VENUE_ADDRESS)).willReturn(AddressValidation.refused(Asset.ETH,
        VENUE_ADDRESS, AddressRefusalReason.NOT_VALID_ON_NETWORK, "Not valid."));

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: an earlier attempt may have sent it, and it "
          .formatted(transfer.publicId()) + "may not be sent again: The destination address is not valid for ETH");
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).should().unclaim(transfer, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
    }
  }

  @Nested
  class WhenTheVendorAcceptedTheSend {

    @ParameterizedTest
    @MethodSource("com.cryptoswap.custody.domain.transfer.TransferServiceTest#sendsTheVendorReports")
    void shouldReportTheSendTheVendorHoldsWithoutSendingAgain(VendorSend.Sent sent) {
      // given
      var transfer = recorded(SWEEP_REQUEST, acceptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(Optional.of(sent));

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).should().report(transfer.publicId(), sent.transfer().vendorTransferId(),
        sent.transfer().transactionHash(), sent);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.custody.domain.transfer.TransferServiceTest#lookUpsThatSettleNothing")
    void shouldLeaveItAsItIsWhenTheLookUpReportsNoSentTransfer(Optional<VendorSend> found) {
      // given
      var transfer = recorded(SWEEP_REQUEST, acceptedTransfer(SWEEP_REQUEST));
      given(wallet.findSent(transfer.order())).willReturn(found);

      // when
      service.handle(SWEEP_REQUEST);

      // then
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldLeaveItInFlightWhenTheVendorIsUnavailable() {
      // given
      var transfer = recorded(SWEEP_REQUEST, acceptedTransfer(SWEEP_REQUEST));
      var unavailable = WalletServerException.whileFetchingTransfer(Asset.ETH, new RuntimeException("timeout"));
      given(wallet.findSent(transfer.order())).willThrow(unavailable);

      // when / then
      assertThatThrownBy(() -> service.handle(SWEEP_REQUEST)).isSameAs(unavailable);
      then(commandHandler).should().record(SWEEP_REQUEST);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }
  }

  static Stream<VendorSend.Sent> sendsTheVendorReports() {
    return Stream.of(new VendorSend.Sent(SOME_CONFIRMED), new VendorSend.Sent(SOME_SENT));
  }

  static Stream<Optional<VendorSend>> lookUpsThatSettleNothing() {
    return Stream.of(Optional.empty(), Optional.of(new VendorSend.MovedNoCoins(DEAD_SEND)),
      Optional.of(new VendorSend.ReplacedUnresolved("BitGo reports the send replaced, and it cannot be read")));
  }

  @Test
  void shouldDoNothingForARequestThatHasSettled() {
    // given
    recorded(SWEEP_REQUEST, completedTransfer(SWEEP_REQUEST));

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
    void shouldHoldARecordedDepositNoExchangeHeldThenSendIt() {
      // given
      var transfer = recorded(request, newTransfer(request));
      givenValid(transfer);
      givenTheDeposit();
      var earlierFailed = failedTransfer(request);
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(transfer,
        earlierFailed));
      var held = transfer.holdDeposit().transfer();
      given(commandHandler.holdDeposit(transfer)).willReturn(held);
      var attempted = givenAttemptRecorded(held);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(request);

      // then
      var inOrder = inOrder(commandHandler, wallet);
      then(commandHandler).should(inOrder).holdDeposit(transfer);
      then(commandHandler).should(inOrder).recordSendAttempt(held);
      then(wallet).should(inOrder).send(transfer.order());
      then(commandHandler).should(inOrder).accept(attempted, SOME_SENT);
    }

    @Test
    void shouldFailWithoutSendingWhenAnotherReturnHeldTheDepositFirst() {
      // given
      var transfer = recorded(request, newTransfer(request));
      givenValid(transfer);
      givenTheDeposit();
      var winner = newTransfer(request);
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(transfer),
        List.of(winner, transfer));
      willThrow(DepositReturnedException.of(SOME_TRANSFER_ID, SOME_ETH_ADDRESS, new IllegalStateException()))
        .given(commandHandler).holdDeposit(transfer);

      // when
      service.handle(request);

      // then
      then(commandHandler).should().record(request);
      then(commandHandler).should().holdDeposit(transfer);
      then(commandHandler).should().fail(transfer,
        "The deposit is returned by transfer " + winner.publicId());
      then(commandHandler).shouldHaveNoMoreInteractions();
      then(wallet).shouldHaveNoInteractions();
    }

    @Test
    void shouldLeaveTheReturnInFlightWhenTheReturnHoldingTheDepositIsNotFound() {
      // given
      var transfer = recorded(request, newTransfer(request));
      givenValid(transfer);
      givenTheDeposit();
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(transfer));
      var refusal = DepositReturnedException.of(SOME_TRANSFER_ID, SOME_ETH_ADDRESS, new IllegalStateException());
      willThrow(refusal).given(commandHandler).holdDeposit(transfer);

      // when / then
      assertThatThrownBy(() -> service.handle(request)).isSameAs(refusal);
      then(commandHandler).should().unclaim(transfer, false);
      then(wallet).shouldHaveNoInteractions();
    }

    @Test
    void shouldFailWithoutSendingWhenAnotherReturnOfTheDepositWasSent() {
      // given
      var transfer = recorded(request, newTransfer(request));
      givenValid(transfer);
      givenTheDeposit();
      var earlier = completedTransfer(request);
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(earlier, transfer));

      // when
      service.handle(request);

      // then
      then(commandHandler).should().record(request);
      then(commandHandler).should().fail(transfer,
        "The deposit is returned by transfer " + earlier.publicId());
      then(commandHandler).shouldHaveNoMoreInteractions();
      then(wallet).shouldHaveNoInteractions();
    }

    @Test
    void shouldLeaveAnAttemptedReturnInFlightWhenAnotherReturnOfTheDepositIsFound() {
      // given
      var transfer = recorded(request, attemptedTransfer(request).holdDeposit().transfer());
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      givenTheDeposit();
      var other = newTransfer(request);
      given(transfers.findReturnsOf(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(List.of(other, transfer));

      // when / then
      assertThatThrownBy(() -> service.handle(request))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: an earlier attempt may have sent it, and it "
          .formatted(transfer.publicId()) + "may not be sent again: The deposit is returned by transfer "
          + other.publicId());
      then(commandHandler).should().record(request);
      then(commandHandler).should().unclaim(transfer, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.custody.domain.transfer.TransferServiceTest#mismatchedDeposits")
    void shouldFailWithoutSendingWhenTheDepositDoesNotMatch(Optional<Deposit> deposit, String reason) {
      // given
      var transfer = recorded(request, newTransfer(request));
      givenValid(transfer);
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(deposit);

      // when
      service.handle(request);

      // then
      then(commandHandler).should().record(request);
      then(commandHandler).should().fail(transfer, reason);
      then(commandHandler).shouldHaveNoMoreInteractions();
      then(wallet).shouldHaveNoInteractions();
    }

    @Test
    void shouldSendTheReturnOfADepositConfirmedUnderTheCountItWasRecordedWith() {
      // given
      var transfer = recorded(request, newTransfer(request));
      givenValid(transfer);
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS))
        .willReturn(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, ETH_CONFIRMATIONS)));
      given(thresholds.requiredFor(Asset.ETH)).willReturn(ETH_CONFIRMATIONS + 8);
      var held = transfer.holdDeposit().transfer();
      given(commandHandler.holdDeposit(transfer)).willReturn(held);
      var attempted = givenAttemptRecorded(held);
      given(wallet.send(transfer.order())).willReturn(new VendorSend.Sent(SOME_SENT));

      // when
      service.handle(request);

      // then
      then(commandHandler).should().accept(attempted, SOME_SENT);
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.custody.domain.transfer.TransferServiceTest#depositsNotReturnable")
    void shouldLeaveAnAttemptedReturnInFlightWhenItsDepositIsNoLongerReturnable(Deposit deposit, String reason) {
      // given
      var transfer = recorded(request, attemptedTransfer(request));
      given(wallet.findSent(transfer.order())).willReturn(Optional.empty());
      givenValid(transfer);
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)).willReturn(Optional.of(deposit));

      // when / then
      assertThatThrownBy(() -> service.handle(request))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: an earlier attempt may have sent it, and it "
          .formatted(transfer.publicId()) + "may not be sent again: " + reason);
      then(commandHandler).should().record(request);
      then(commandHandler).should().unclaim(transfer, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
      then(wallet).should().findSent(transfer.order());
      then(wallet).shouldHaveNoMoreInteractions();
    }

    private void givenTheDeposit() {
      given(deposits.findByTransferIdAndAddress(SOME_TRANSFER_ID, SOME_ETH_ADDRESS))
        .willReturn(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, ETH_CONFIRMATIONS)));
    }
  }

  static Stream<Arguments> depositsNotReturnable() {
    return Stream.of(
      Arguments.of(droppedDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, ETH_CONFIRMATIONS),
        "The deposit was dropped from the chain"),
      Arguments.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, ETH_CONFIRMATIONS - 1),
        "The deposit has 11 of the 12 confirmations ETH requires"));
  }

  static Stream<Arguments> mismatchedDeposits() {
    return Stream.of(
      Arguments.of(Optional.empty(), "No deposit %s to %s is recorded".formatted(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)),
      Arguments.of(Optional.of(seenDeposit(SOME_ETH_ADDRESS, CryptoAmount.of("0.5", Asset.USDT_ERC20), null, 1)),
        "The deposit is in USDT_ERC20, not ETH"),
      Arguments.of(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 1)),
        "The deposit was not made to this Exchange's Deposit Address"),
      Arguments.of(Optional.of(droppedDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, ETH_CONFIRMATIONS)),
        "The deposit was dropped from the chain"),
      Arguments.of(Optional.of(depositRecordedBefore176(SOME_ETH_ADDRESS, eth("0.5"), ETH_CONFIRMATIONS - 1)),
        "The deposit has 11 of the 12 confirmations ETH requires"),
      Arguments.of(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, ETH_CONFIRMATIONS - 1)),
        "The deposit has 11 of the 12 confirmations ETH requires"),
      Arguments.of(Optional.of(seenDeposit(SOME_ETH_ADDRESS, eth("0.3"), null, ETH_CONFIRMATIONS)),
        "The amount 0.4 is more than the deposit of 0.3"));
  }

  private Transfer recorded(RequestTransfer request, Transfer transfer) {
    given(commandHandler.record(request)).willReturn(transfer);
    return transfer;
  }

  private Transfer givenAttemptRecorded(Transfer transfer) {
    var attempted = transfer.recordSendAttempt(CLAIM_ENDED_CLOCK, CLAIM_DURATION).transfer();
    given(commandHandler.recordSendAttempt(transfer)).willReturn(attempted);
    return attempted;
  }

  private void givenValid(Transfer transfer) {
    var destination = Objects.requireNonNull(transfer.destinationAddress());
    given(addressValidator.validate(transfer.asset(), destination))
      .willReturn(AddressValidation.valid(transfer.asset(), destination));
  }
}

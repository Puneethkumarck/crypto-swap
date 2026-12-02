package com.cryptoswap.custody.domain.transfer;

import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_CHAIN_FAILURE;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_CONFIRMED;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.acceptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.transfer.model.core.OutgoingTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.wallet.Wallet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferConfirmationServiceTest {

  private static final String HOLDING_ADDRESS = "0xFb6916095ca1df60bB79Ce92cE3Ea74c37c5d359";
  private static final SentTransfer CONFIRMED_NOWHERE = new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, null,
    SOME_CONFIRMED.networkFee(), true);

  @Mock
  private TransferRepository transfers;

  @Mock
  private TransferCommandHandler commandHandler;

  @Mock
  private Wallet wallet;

  @InjectMocks
  private TransferConfirmationService service;

  @Test
  void shouldReportTheSendOfTheTransferItsSequenceIdNames() {
    // given
    var transfer = acceptedTransfer(SWEEP_REQUEST);
    var send = new OutgoingTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, transfer.publicId().toString(), List.of(),
      new VendorSend.Sent(CONFIRMED_NOWHERE));
    given(transfers.findByPublicId(transfer.publicId())).willReturn(Optional.of(transfer));

    // when
    service.receive(send);

    // then
    then(commandHandler).should().report(transfer.publicId(), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      new VendorSend.Sent(SOME_CONFIRMED));
  }

  @Test
  void shouldMatchASendWithoutASequenceIdByItsRecordedTransferId() {
    // given
    var transfer = acceptedTransfer(SWEEP_REQUEST);
    var send = new OutgoingTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, null, List.of(),
      new VendorSend.MovedNoCoins(SOME_CHAIN_FAILURE));
    given(transfers.findBySentReference(SOME_VENDOR_TRANSFER_ID)).willReturn(Optional.of(transfer));

    // when
    service.receive(send);

    // then
    then(commandHandler).should().report(transfer.publicId(), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      new VendorSend.MovedNoCoins(SOME_CHAIN_FAILURE));
  }

  @Test
  void shouldMatchASendByItsRecordedHash() {
    // given
    var transfer = acceptedTransfer(SWEEP_REQUEST);
    var send = new OutgoingTransfer(OTHER_TRANSFER_ID, SOME_SEND_HASH, "not-one-of-ours", List.of(),
      new VendorSend.Sent(CONFIRMED_NOWHERE));
    given(transfers.findBySentReference(OTHER_TRANSFER_ID)).willReturn(Optional.empty());
    given(transfers.findBySentReference(SOME_SEND_HASH)).willReturn(Optional.of(transfer));

    // when
    service.receive(send);

    // then
    then(commandHandler).should().report(transfer.publicId(), OTHER_TRANSFER_ID, SOME_SEND_HASH,
      new VendorSend.Sent(SOME_CONFIRMED));
  }

  @Test
  void shouldMatchAReplacementByTheSendItReplaced() {
    // given
    var transfer = acceptedTransfer(SWEEP_REQUEST);
    var replacement = new SentTransfer(OTHER_TRANSFER_ID, OTHER_TX_HASH, null, null, true);
    var send = new OutgoingTransfer(OTHER_TRANSFER_ID, OTHER_TX_HASH, null, List.of("abc", SOME_VENDOR_TRANSFER_ID),
      new VendorSend.Sent(replacement));
    given(transfers.findBySentReference(OTHER_TRANSFER_ID)).willReturn(Optional.empty());
    given(transfers.findBySentReference(OTHER_TX_HASH)).willReturn(Optional.empty());
    given(transfers.findBySentReference("abc")).willReturn(Optional.empty());
    given(transfers.findBySentReference(SOME_VENDOR_TRANSFER_ID)).willReturn(Optional.of(transfer));

    // when
    service.receive(send);

    // then
    then(commandHandler).should().report(transfer.publicId(), OTHER_TRANSFER_ID, OTHER_TX_HASH,
      new VendorSend.Sent(replacement.withDestination(VENUE_ADDRESS)));
  }

  @Test
  void shouldReportAMoveToTheHoldingWalletAsSentToItsAddress() {
    // given
    var move = acceptedTransfer(requestTransferBuilder().purpose(TransferPurpose.MOVE_TO_HOLDING)
      .destinationAddress(null).build());
    var send = new OutgoingTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, move.publicId().toString(), List.of(),
      new VendorSend.Sent(CONFIRMED_NOWHERE));
    given(transfers.findByPublicId(move.publicId())).willReturn(Optional.of(move));
    given(wallet.holdingAddressOf(Asset.ETH)).willReturn(HOLDING_ADDRESS);

    // when
    service.receive(send);

    // then
    then(commandHandler).should().report(move.publicId(), SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      new VendorSend.Sent(CONFIRMED_NOWHERE.withDestination(HOLDING_ADDRESS)));
  }

  @Test
  void shouldIgnoreASendThatMatchesNoTransfer() {
    // given
    var send = new OutgoingTransfer(OTHER_TRANSFER_ID, OTHER_TX_HASH, null, List.of(),
      new VendorSend.Sent(CONFIRMED_NOWHERE));
    given(transfers.findBySentReference(OTHER_TRANSFER_ID)).willReturn(Optional.empty());
    given(transfers.findBySentReference(OTHER_TX_HASH)).willReturn(Optional.empty());

    // when
    service.receive(send);

    // then
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldReportNothingOfASendWithoutAHashYet() {
    // given
    var transfer = acceptedTransfer(SWEEP_REQUEST);
    var send = new OutgoingTransfer(SOME_VENDOR_TRANSFER_ID, null, transfer.publicId().toString(), List.of(), null);
    given(transfers.findByPublicId(transfer.publicId())).willReturn(Optional.of(transfer));

    // when
    service.receive(send);

    // then
    then(commandHandler).shouldHaveNoInteractions();
  }
}

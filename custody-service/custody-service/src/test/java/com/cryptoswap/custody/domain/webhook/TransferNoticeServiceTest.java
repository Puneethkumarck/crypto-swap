package com.cryptoswap.custody.domain.webhook;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.ETH_NOTICE;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.credit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.deposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.droppedTransfer;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_CONFIRMED;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.deposit.DepositCommandHandler;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.exceptions.WebhookSignatureException;
import com.cryptoswap.custody.domain.transfer.TransferConfirmationService;
import com.cryptoswap.custody.domain.transfer.model.core.OutgoingTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.wallet.model.core.VendorTransfer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferNoticeServiceTest {

  private static final byte[] BODY = "{\"type\":\"transfer\"}".getBytes(StandardCharsets.UTF_8);
  private static final String SIGNATURE = "ab".repeat(32);
  private static final TransferNotice HOLDING_NOTICE = new TransferNotice(Asset.ETH, SOME_TRANSFER_ID,
    WalletSource.HOLDING);

  @Mock
  private Wallet wallet;

  @Mock
  private DepositCommandHandler deposits;

  @Mock
  private TransferConfirmationService confirmations;

  @InjectMocks
  private TransferNoticeService service;

  @Test
  void shouldRecordADepositAsTheVendorReportsIt() {
    // given
    var transfer = deposit(0, credit(SOME_ETH_ADDRESS, eth("0.5")));
    given(wallet.readTransferNotice(BODY, SIGNATURE)).willReturn(Optional.of(ETH_NOTICE));
    given(wallet.fetchTransfer(ETH_NOTICE)).willReturn(new VendorTransfer.Receive(transfer));

    // when
    service.receive(BODY, SIGNATURE);

    // then
    then(deposits).should().record(transfer);
    then(confirmations).shouldHaveNoInteractions();
  }

  @Test
  void shouldHandADroppedReceiveIntoTheDepositWalletToTheDeposits() {
    // given
    var transfer = droppedTransfer();
    given(wallet.readTransferNotice(BODY, SIGNATURE)).willReturn(Optional.of(ETH_NOTICE));
    given(wallet.fetchTransfer(ETH_NOTICE)).willReturn(new VendorTransfer.Receive(transfer));

    // when
    service.receive(BODY, SIGNATURE);

    // then
    then(deposits).should().record(transfer);
    then(confirmations).shouldHaveNoInteractions();
  }

  @Test
  void shouldNeverDropADepositForAReceiveIntoAHoldingWallet() {
    // given
    given(wallet.readTransferNotice(BODY, SIGNATURE)).willReturn(Optional.of(HOLDING_NOTICE));
    given(wallet.fetchTransfer(HOLDING_NOTICE)).willReturn(new VendorTransfer.Receive(droppedTransfer()));

    // when
    service.receive(BODY, SIGNATURE);

    // then
    then(deposits).shouldHaveNoInteractions();
    then(confirmations).shouldHaveNoInteractions();
  }

  @Test
  void shouldHandASendToTheTransfers() {
    // given
    var send = new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, null, List.of(),
      new VendorSend.Sent(SOME_CONFIRMED));
    given(wallet.readTransferNotice(BODY, SIGNATURE)).willReturn(Optional.of(HOLDING_NOTICE));
    given(wallet.fetchTransfer(HOLDING_NOTICE)).willReturn(new VendorTransfer.Send(send));

    // when
    service.receive(BODY, SIGNATURE);

    // then
    then(confirmations).should().receive(send);
    then(deposits).shouldHaveNoInteractions();
  }

  @Test
  void shouldNeverRecordAReceiveIntoAHoldingWalletAsADeposit() {
    // given
    var transfer = deposit(3, credit(SOME_ETH_ADDRESS, eth("0.5")));
    given(wallet.readTransferNotice(BODY, SIGNATURE)).willReturn(Optional.of(HOLDING_NOTICE));
    given(wallet.fetchTransfer(HOLDING_NOTICE)).willReturn(new VendorTransfer.Receive(transfer));

    // when
    service.receive(BODY, SIGNATURE);

    // then
    then(deposits).shouldHaveNoInteractions();
    then(confirmations).shouldHaveNoInteractions();
  }

  @Test
  void shouldFetchNothingForAWebhookAboutNoTransferOfOurs() {
    // given
    given(wallet.readTransferNotice(BODY, SIGNATURE)).willReturn(Optional.empty());

    // when
    service.receive(BODY, SIGNATURE);

    // then
    then(wallet).should().readTransferNotice(BODY, SIGNATURE);
    then(wallet).shouldHaveNoMoreInteractions();
    then(deposits).shouldHaveNoInteractions();
    then(confirmations).shouldHaveNoInteractions();
  }

  @Test
  void shouldFetchNothingForAWebhookWithoutAValidSignature() {
    // given
    given(wallet.readTransferNotice(BODY, null)).willThrow(WebhookSignatureException.missing());

    // when / then
    assertThatThrownBy(() -> service.receive(BODY, null)).isInstanceOf(WebhookSignatureException.class);
    then(wallet).shouldHaveNoMoreInteractions();
    then(deposits).shouldHaveNoInteractions();
  }
}

package com.cryptoswap.custody.domain.transfer.model.events;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.exceptions.InvalidTransferRequestException;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import com.cryptoswap.custody.test.fixtures.DepositFixtures;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class RequestTransferTest {

  private static final String PREFIX = "Transfer request sweep-6f1c1b0e is not valid: ";

  private record PurposeFacts(TransferPurpose purpose, WalletSource source, boolean toHolding,
    boolean returnsDeposit) {
  }

  @Test
  void shouldTakeEachPurposesShape() {
    // when
    var requests = List.of(
      requestTransferBuilder().build(),
      requestTransferBuilder().purpose(TransferPurpose.REFUND).build(),
      requestTransferBuilder().purpose(TransferPurpose.MOVE_TO_HOLDING).destinationAddress(null).build(),
      requestTransferBuilder().purpose(TransferPurpose.REFUND_FROM_HOLDING).build(),
      returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS));

    // then
    assertThat(requests.stream().map(RequestTransfer::purpose)).containsExactly(TransferPurpose.values());
  }

  @Test
  void shouldSendEachPurposeFromItsWallet() {
    // given
    var expected = List.of(
      new PurposeFacts(TransferPurpose.SWEEP_TO_VENUE, WalletSource.DEPOSITS, false, false),
      new PurposeFacts(TransferPurpose.REFUND, WalletSource.DEPOSITS, false, false),
      new PurposeFacts(TransferPurpose.MOVE_TO_HOLDING, WalletSource.DEPOSITS, true, false),
      new PurposeFacts(TransferPurpose.REFUND_FROM_HOLDING, WalletSource.HOLDING, false, false),
      new PurposeFacts(TransferPurpose.RETURN_DEPOSIT, WalletSource.DEPOSITS, false, true));

    // when
    var actual = Arrays.stream(TransferPurpose.values())
      .map(purpose -> new PurposeFacts(purpose, purpose.source(), purpose.sendsToHolding(), purpose.returnsDeposit()))
      .toList();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAnExchangePurposeWithoutAnExchange() {
    // when / then
    assertThatThrownBy(() -> requestTransferBuilder().exchangeId(null).build())
      .isInstanceOf(InvalidTransferRequestException.class)
      .hasMessage(PREFIX + "SWEEP_TO_VENUE needs an Exchange ID");
  }

  @Test
  void shouldRefuseAMoveToTheHoldingWalletWithADestination() {
    // when / then
    assertThatThrownBy(() -> requestTransferBuilder().purpose(TransferPurpose.MOVE_TO_HOLDING).build())
      .isInstanceOf(InvalidTransferRequestException.class)
      .hasMessage(PREFIX + "a move to the holding wallet names no destination");
  }

  @Test
  void shouldRefuseARefundWithoutADestination() {
    // when / then
    assertThatThrownBy(() -> requestTransferBuilder().purpose(TransferPurpose.REFUND).destinationAddress(null)
      .build())
      .isInstanceOf(InvalidTransferRequestException.class)
      .hasMessage(PREFIX + "REFUND needs a destination address");
  }

  @Test
  void shouldRefuseAReturnThatNamesHalfADeposit() {
    // when / then
    assertThatThrownBy(() -> requestTransferBuilder().purpose(TransferPurpose.RETURN_DEPOSIT)
      .depositTransferId(DepositFixtures.SOME_TRANSFER_ID).build())
      .isInstanceOf(InvalidTransferRequestException.class)
      .hasMessage(PREFIX + "a return names the deposit's transfer ID and Deposit Address");
  }

  @Test
  void shouldRefuseASweepThatNamesADeposit() {
    // when / then
    assertThatThrownBy(() -> requestTransferBuilder().depositAddress(SOME_ETH_ADDRESS).build())
      .isInstanceOf(InvalidTransferRequestException.class)
      .hasMessage(PREFIX + "SWEEP_TO_VENUE names no deposit");
  }

  @Test
  void shouldRefuseAnAmountThatIsNotPositive() {
    // when / then
    assertThatThrownBy(() -> requestTransferBuilder().amount(CryptoAmount.of("0", Asset.ETH)).build())
      .isInstanceOf(InvalidTransferRequestException.class)
      .hasMessage(PREFIX + "the amount must be positive");
  }
}

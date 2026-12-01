package com.cryptoswap.custody.application.stream.mapper;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.RELEASE_COMMAND;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.SOME_TRANSFER_REFERENCE;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.SOME_VENUE_ADDRESS;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.depositaddress.model.events.ReleaseDepositAddress;
import com.cryptoswap.custody.domain.exceptions.InvalidTransferRequestException;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TransferCommandMapperTest {

  private final TransferCommandMapper mapper = new TransferCommandMapperImpl();

  @Test
  void shouldMapARequestToTheDomain() {
    // given
    var command = requestTransferCommandBuilder().asset(AssetCode.USDT_ERC20).amount(new BigDecimal("100.25"))
      .build();
    var expected = new RequestTransfer(SOME_TRANSFER_REFERENCE, TransferPurpose.SWEEP_TO_VENUE, SOME_EXCHANGE_ID,
      CryptoAmount.of("100.25", Asset.USDT_ERC20), SOME_VENUE_ADDRESS, null, null);

    // when
    var actual = mapper.toDomain(command);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAnAmountWithMoreDecimalPlacesThanItsAsset() {
    // given
    var command = requestTransferCommandBuilder().asset(AssetCode.USDT_ERC20).amount(new BigDecimal("1.0000001"))
      .build();

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(command))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("USDT_ERC20 has 6 decimal places; 1.0000001 has more");
  }

  @Test
  void shouldRefuseARequestThatDoesNotFitItsPurpose() {
    // given
    var command = requestTransferCommandBuilder().exchangeId(null).build();

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(command))
      .isInstanceOf(InvalidTransferRequestException.class)
      .hasMessage("Transfer request %s is not valid: SWEEP_TO_VENUE needs an Exchange ID"
        .formatted(SOME_TRANSFER_REFERENCE));
  }

  @Test
  void shouldMapARelease() {
    // when
    var actual = mapper.toDomain(RELEASE_COMMAND);

    // then
    assertThat(actual).isEqualTo(new ReleaseDepositAddress(SOME_EXCHANGE_ID));
  }
}

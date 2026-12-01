package com.cryptoswap.custody.domain.address;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.wallet.Wallet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AddressValidatorTest {

  @Mock
  private Wallet wallet;

  @InjectMocks
  private AddressValidator addressValidator;

  @Test
  void shouldAcceptAnAddressTheVendorAccepts() {
    // given
    given(wallet.isValidAddress(Asset.USDC_ERC20, SOME_ETH_ADDRESS)).willReturn(true);
    var expected = new AddressValidation(Asset.USDC_ERC20, SOME_ETH_ADDRESS, true, null, null);

    // when
    var actual = addressValidator.validate(Asset.USDC_ERC20, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldRefuseABitcoinAddressForEtherWithoutAskingTheVendor() {
    // given
    var expected = new AddressValidation(Asset.ETH, SOME_BTC_LEGACY_ADDRESS, false, AddressRefusalReason.WRONG_FORMAT,
      "This address does not have the Ethereum format: 0x followed by 40 hexadecimal characters.");

    // when
    var actual = addressValidator.validate(Asset.ETH, SOME_BTC_LEGACY_ADDRESS);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnEtherAddressForBitcoinWithoutAskingTheVendor() {
    // given
    var expected = new AddressValidation(Asset.BTC, SOME_ETH_ADDRESS, false, AddressRefusalReason.WRONG_FORMAT,
      "This address does not have the Bitcoin format: a legacy address starting with 1 or 3, "
        + "or a bech32 address starting with bc1, all in lower or all in upper case.");

    // when
    var actual = addressValidator.validate(Asset.BTC, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    then(wallet).shouldHaveNoInteractions();
  }

  // BitGo checks an Ethereum address's shape only, so a broken EIP-55 checksum is refused here.
  @ParameterizedTest
  @EnumSource(value = Asset.class, names = {"ETH", "USDT_ERC20", "USDC_ERC20"})
  void shouldRefuseAnEthereumAddressWithABrokenChecksumWithoutAskingTheVendor(Asset asset) {
    // given
    var mistyped = "0x742d35cC6634C0532925a3b844Bc454e4438f44e";
    var expected = new AddressValidation(asset, mistyped, false, AddressRefusalReason.NOT_VALID_ON_NETWORK,
      "This address is not a valid Ethereum address. Check it for a mistyped or missing character.");

    // when
    var actual = addressValidator.validate(asset, mistyped);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    then(wallet).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnAddressTheVendorRejects() {
    // given
    given(wallet.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS)).willReturn(false);
    var expected = new AddressValidation(Asset.BTC, SOME_BTC_BECH32_ADDRESS, false,
      AddressRefusalReason.NOT_VALID_ON_NETWORK,
      "This address is not a valid Bitcoin address. Check it for a mistyped or missing character.");

    // when
    var actual = addressValidator.validate(Asset.BTC, SOME_BTC_BECH32_ADDRESS);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }
}

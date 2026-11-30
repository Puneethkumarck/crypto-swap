package com.cryptoswap.custody.domain.address;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Network;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class AddressFormatTest {

  @ParameterizedTest
  @ValueSource(strings = {
    "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa",
    "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy",
    "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
    "bc1p5d7rjq7g6rdk2yhzks9smlaqtedr4dekq08ge8ztwac72sfr9rusxg3297",
    "BC1QAR0SRRR7XFKVY5L643LYDNW9RE59GTZZWF5MDQ"})
  void shouldAcceptBitcoinAddresses(String address) {
    // when / then
    assertThat(AddressFormat.BITCOIN.matches(address)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "",
    "2A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa",
    "1A1zP1eP5QGefi2DMPTfTL5SLmv7Divf0a",
    "1A1z",
    "BC1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
    "bc1QAR0SRRR7XFKVY5L643LYDNW9RE59GTZZWF5MDQ",
    "BC1QAR0SRRR7XFKVY5L643LYDNW9RE59GTZZWF5MDB",
    "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdb",
    "tb1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
    "0x742d35Cc6634C0532925a3b844Bc454e4438f44e",
    " 1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"})
  void shouldRefuseWhatIsNotABitcoinAddress(String address) {
    // when / then
    assertThat(AddressFormat.BITCOIN.matches(address)).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "0x742d35Cc6634C0532925a3b844Bc454e4438f44e",
    "0x52908400098527886e0f7030069857d2e4169ee7",
    "0x8617E340B3D01FA5F11F306F4090FD50E238070D"})
  void shouldAcceptEthereumAddresses(String address) {
    // when / then
    assertThat(AddressFormat.ETHEREUM.matches(address)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "",
    "742d35Cc6634C0532925a3b844Bc454e4438f44e",
    "0x742d35Cc6634C0532925a3b844Bc454e4438f44",
    "0x742d35Cc6634C0532925a3b844Bc454e4438f44e0",
    "0x742d35Cc6634C0532925a3b844Bc454e4438f44g",
    "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"})
  void shouldRefuseWhatIsNotAnEthereumAddress(String address) {
    // when / then
    assertThat(AddressFormat.ETHEREUM.matches(address)).isFalse();
  }

  @ParameterizedTest
  @EnumSource(Network.class)
  void shouldHaveAFormatForEveryNetwork(Network network) {
    // when
    var format = AddressFormat.of(network);

    // then
    assertThat(format.name()).isEqualTo(network.name());
  }
}

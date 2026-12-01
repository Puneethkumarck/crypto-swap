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

  // EIP-55's own examples, and addresses in one case, which carry no checksum.
  @ParameterizedTest
  @ValueSource(strings = {
    "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed",
    "0xfB6916095ca1df60bB79Ce92cE3Ea74c37c5d359",
    "0xdbF03B407c01E7cD3CBea99509d93f8DDDC8C6FB",
    "0xD1220A0cf47c7B9Be7A2E6BA89F429762e7b9aDb",
    "0x52908400098527886E0F7030069857D2E4169EE7",
    "0xde709f2102306220921060314715629080e2fb77"})
  void shouldAcceptAnEthereumAddressWhoseChecksumHolds(String address) {
    // when / then
    assertThat(AddressFormat.ETHEREUM.checksumHolds(address)).isTrue();
  }

  // One letter's case flipped, and one hex character replaced, in mixed-case addresses.
  @ParameterizedTest
  @ValueSource(strings = {
    "0x5aaeb6053F3E94C9b9A09f33669435E7Ef1BeAed",
    "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAeD",
    "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAee",
    "0x742d35Cc6634C0532925a3b844Bc454e4438f44f"})
  void shouldRefuseAnEthereumAddressWhoseChecksumFails(String address) {
    // when / then
    assertThat(AddressFormat.ETHEREUM.checksumHolds(address)).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq", "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"})
  void shouldLeaveBitcoinChecksumsToTheVendor(String address) {
    // when / then
    assertThat(AddressFormat.BITCOIN.checksumHolds(address)).isTrue();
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

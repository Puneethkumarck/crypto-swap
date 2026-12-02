package com.cryptoswap.exchange.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class InvalidAddressExceptionTest {

  private record Refusal(InvalidAddressException.Role role, String message) {
  }

  @ParameterizedTest
  @MethodSource("refusals")
  void shouldNameTheAddressTheAssetAndTheCause(InvalidAddressException.Role role, Asset asset,
    AddressVerdict verdict, String message) {
    // when
    var actual = InvalidAddressException.of(role, asset, verdict);

    // then
    assertThat(new Refusal(actual.role(), actual.getMessage())).isEqualTo(new Refusal(role, message));
  }

  static Stream<Arguments> refusals() {
    return Stream.of(
      Arguments.of(InvalidAddressException.Role.RECIPIENT, Asset.ETH, AddressVerdict.WRONG_FORMAT,
        "The Recipient Address is not a valid ETH address: it does not have the format of an address on the "
          + "Ethereum network"),
      Arguments.of(InvalidAddressException.Role.RECIPIENT, Asset.USDT, AddressVerdict.NOT_VALID_ON_NETWORK,
        "The Recipient Address is not a valid USDT address: it fails the Ethereum network's check, which is "
          + "often a typing mistake"),
      Arguments.of(InvalidAddressException.Role.REFUND, Asset.BTC, AddressVerdict.WRONG_FORMAT,
        "The Refund Address is not a valid BTC address: it does not have the format of an address on the "
          + "Bitcoin network"));
  }
}

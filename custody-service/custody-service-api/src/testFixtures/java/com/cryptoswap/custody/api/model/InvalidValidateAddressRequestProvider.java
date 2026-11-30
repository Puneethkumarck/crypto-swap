package com.cryptoswap.custody.api.model;

import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Each invalid request with the field at fault and its message.
public class InvalidValidateAddressRequestProvider implements ArgumentsProvider {

  private static final String ADDRESS = CustodyApiFixtures.SOME_ETH_ADDRESS;

  // The nulls are the point: they are what a caller may send.
  @SuppressWarnings("NullAway")
  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(new ValidateAddressRequest(null, ADDRESS), "asset", "must not be null"),
      Arguments.of(new ValidateAddressRequest(AssetCode.ETH, null), "address", "must not be blank"),
      Arguments.of(new ValidateAddressRequest(AssetCode.ETH, ""), "address", "must not be blank"),
      Arguments.of(new ValidateAddressRequest(AssetCode.ETH, " "), "address", "must not be blank"));
  }
}

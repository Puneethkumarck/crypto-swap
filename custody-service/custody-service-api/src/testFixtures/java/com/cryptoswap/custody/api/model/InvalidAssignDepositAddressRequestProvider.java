package com.cryptoswap.custody.api.model;

import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Each invalid request with the field at fault and its message.
public class InvalidAssignDepositAddressRequestProvider implements ArgumentsProvider {

  // The null is the point: it is what a caller may send.
  @SuppressWarnings("NullAway")
  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(Arguments.of(new AssignDepositAddressRequest(null), "asset", "must not be null"));
  }
}

package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundAddressRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Refund Address requests with one field at fault, and the error each field gets (#31).
public class InvalidRefundAddressRequestProvider implements ArgumentsProvider {

  private static final String NOT_AN_ACTION_SECRET = "must match \"[A-Za-z0-9_-]{43,128}\"";

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(refundAddressRequestBuilder().refundAddress(null).build(),
        Map.of("refundAddress", List.of("must not be blank"))),
      Arguments.of(refundAddressRequestBuilder().refundAddress(" ").build(),
        Map.of("refundAddress", List.of("must not be blank"))),
      Arguments.of(refundAddressRequestBuilder().refundAddress("a".repeat(129)).build(),
        Map.of("refundAddress", List.of("size must be between 0 and 128"))),
      Arguments.of(refundAddressRequestBuilder().actionSecret(null).build(),
        Map.of("actionSecret", List.of("must not be null"))),
      Arguments.of(refundAddressRequestBuilder().actionSecret("too-short").build(),
        Map.of("actionSecret", List.of(NOT_AN_ACTION_SECRET))),
      Arguments.of(refundAddressRequestBuilder().actionSecret("a".repeat(129)).build(),
        Map.of("actionSecret", List.of(NOT_AN_ACTION_SECRET))));
  }
}

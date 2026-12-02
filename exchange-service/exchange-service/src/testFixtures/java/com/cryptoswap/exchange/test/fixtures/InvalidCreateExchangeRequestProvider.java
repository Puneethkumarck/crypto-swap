package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;

import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Creation requests refused for their shape, each with the field at fault: a missing field, an action
// secret that is not 43 to 128 base64url characters, an email that is not one, and an address or amount
// too long.
public class InvalidCreateExchangeRequestProvider implements ArgumentsProvider {

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of("send", createExchangeRequestBuilder().send(null).build()),
      Arguments.of("receive", createExchangeRequestBuilder().receive(null).build()),
      Arguments.of("side", createExchangeRequestBuilder().side(null).build()),
      Arguments.of("amount", createExchangeRequestBuilder().amount(null).build()),
      Arguments.of("amount", createExchangeRequestBuilder().amount(" ").build()),
      Arguments.of("amount", createExchangeRequestBuilder().amount("1".repeat(65)).build()),
      Arguments.of("recipientAddress", createExchangeRequestBuilder().recipientAddress(null).build()),
      Arguments.of("recipientAddress", createExchangeRequestBuilder().recipientAddress("").build()),
      Arguments.of("recipientAddress", createExchangeRequestBuilder().recipientAddress("a".repeat(129)).build()),
      Arguments.of("refundAddress", createExchangeRequestBuilder().refundAddress("").build()),
      Arguments.of("refundAddress", createExchangeRequestBuilder().refundAddress("b".repeat(129)).build()),
      Arguments.of("email", createExchangeRequestBuilder().email("not-an-email").build()),
      Arguments.of("email", createExchangeRequestBuilder().email("a".repeat(250) + "@x.io").build()),
      Arguments.of("actionSecret", createExchangeRequestBuilder().actionSecret(null).build()),
      Arguments.of("actionSecret", createExchangeRequestBuilder().actionSecret("too-short").build()),
      Arguments.of("actionSecret", createExchangeRequestBuilder().actionSecret("a".repeat(129)).build()),
      Arguments.of("actionSecret",
        createExchangeRequestBuilder().actionSecret("q8Zr2vN5xK0bL7cW3mT9pY4dH6sF1gJ2aE8uR5oI0n+")
          .build()));
  }
}

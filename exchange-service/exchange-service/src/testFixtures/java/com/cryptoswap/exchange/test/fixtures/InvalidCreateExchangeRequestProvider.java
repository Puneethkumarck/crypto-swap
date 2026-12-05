package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;

import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Creation requests refused for their shape, each with the field at fault and the messages details.errors
// gives it, sorted: a missing field, an action secret that is not 43 to 128 base64url characters, an
// email that is empty or not one, and an address or amount too long.
public class InvalidCreateExchangeRequestProvider implements ArgumentsProvider {

  private static final String NOT_NULL = "must not be null";
  private static final String NOT_BLANK = "must not be blank";
  private static final String NOT_AN_EMAIL = "must be a well-formed email address";
  private static final String EMAIL_SIZE = "size must be between 1 and 254";
  private static final String ADDRESS_SIZE = "size must be between 1 and 128";
  private static final String NOT_AN_ACTION_SECRET = "must match \"[A-Za-z0-9_-]{43,128}\"";

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      invalid("send", createExchangeRequestBuilder().send(null), NOT_NULL),
      invalid("receive", createExchangeRequestBuilder().receive(null), NOT_NULL),
      invalid("side", createExchangeRequestBuilder().side(null), NOT_NULL),
      invalid("amount", createExchangeRequestBuilder().amount(null), NOT_BLANK),
      invalid("amount", createExchangeRequestBuilder().amount(" "), NOT_BLANK),
      invalid("amount", createExchangeRequestBuilder().amount("1".repeat(65)), "size must be between 0 and 64"),
      invalid("recipientAddress", createExchangeRequestBuilder().recipientAddress(null), NOT_BLANK),
      invalid("recipientAddress", createExchangeRequestBuilder().recipientAddress(""), NOT_BLANK),
      invalid("recipientAddress", createExchangeRequestBuilder().recipientAddress("a".repeat(129)),
        "size must be between 0 and 128"),
      invalid("refundAddress", createExchangeRequestBuilder().refundAddress(""), ADDRESS_SIZE),
      invalid("refundAddress", createExchangeRequestBuilder().refundAddress("b".repeat(129)), ADDRESS_SIZE),
      invalid("email", createExchangeRequestBuilder().email(""), NOT_AN_EMAIL, EMAIL_SIZE),
      invalid("email", createExchangeRequestBuilder().email("not-an-email"), NOT_AN_EMAIL),
      invalid("email", createExchangeRequestBuilder().email("a".repeat(250) + "@x.io"), NOT_AN_EMAIL, EMAIL_SIZE),
      invalid("email", createExchangeRequestBuilder().email("guest@gmail"), NOT_AN_EMAIL),
      invalid("email", createExchangeRequestBuilder().email("\"guest\"@example.com"), NOT_AN_EMAIL),
      invalid("email", createExchangeRequestBuilder().email("a".repeat(65) + "@example.com"), NOT_AN_EMAIL),
      invalid("email", createExchangeRequestBuilder().email("guest@example.c"), NOT_AN_EMAIL),
      invalid("email", createExchangeRequestBuilder().email("guest..x@example.com"), NOT_AN_EMAIL),
      invalid("actionSecret", createExchangeRequestBuilder().actionSecret(null), NOT_NULL),
      invalid("actionSecret", createExchangeRequestBuilder().actionSecret("too-short"), NOT_AN_ACTION_SECRET),
      invalid("actionSecret", createExchangeRequestBuilder().actionSecret("a".repeat(129)), NOT_AN_ACTION_SECRET),
      invalid("actionSecret",
        createExchangeRequestBuilder().actionSecret("q8Zr2vN5xK0bL7cW3mT9pY4dH6sF1gJ2aE8uR5oI0n+"),
        NOT_AN_ACTION_SECRET));
  }

  private static Arguments invalid(String field, CreateExchangeRequest.CreateExchangeRequestBuilder request,
    String... messages) {
    return Arguments.of(request.build(), Map.of(field, List.of(messages)));
  }
}

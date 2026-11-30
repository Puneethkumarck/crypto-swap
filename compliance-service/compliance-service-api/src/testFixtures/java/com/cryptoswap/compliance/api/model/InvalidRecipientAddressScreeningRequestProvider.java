package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.recipientAddressScreeningRequestBuilder;

import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;

// One invalid request per validation rule: the request, the field it breaks and the message.
// Shared by the contract's validation test and the controller test.
public class InvalidRecipientAddressScreeningRequestProvider implements ArgumentsProvider {

  @Override
  @SuppressWarnings("NullAway") // a missing field is what these requests are made of
  public Stream<? extends Arguments> provideArguments(ExtensionContext context) {
    return Stream.of(
      Arguments.of(recipientAddressScreeningRequestBuilder().exchangeId(null).build(), "exchangeId",
        "must not be null"),
      Arguments.of(recipientAddressScreeningRequestBuilder().asset(null).build(), "asset", "must not be null"),
      Arguments.of(recipientAddressScreeningRequestBuilder().address(null).build(), "address",
        "must not be blank"),
      Arguments.of(recipientAddressScreeningRequestBuilder().address(" ").build(), "address",
        "must not be blank"),
      Arguments.of(recipientAddressScreeningRequestBuilder().address("a".repeat(129)).build(), "address",
        "size must be between 0 and 128"));
  }
}

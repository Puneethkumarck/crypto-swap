package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.kycDocumentLinkRequestBuilder;

import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;

// One invalid request per validation rule: the request, the field it breaks and the message.
// Shared by the contract's validation test and the controller test.
public class InvalidKycDocumentLinkRequestProvider implements ArgumentsProvider {

  @Override
  @SuppressWarnings("NullAway") // a missing field is what these requests are made of
  public Stream<? extends Arguments> provideArguments(ExtensionContext context) {
    return Stream.of(
      Arguments.of(kycDocumentLinkRequestBuilder().documentReference(null).build(), "documentReference",
        "must not be blank"),
      Arguments.of(kycDocumentLinkRequestBuilder().documentReference("d".repeat(257)).build(), "documentReference",
        "size must be between 0 and 256"),
      Arguments.of(kycDocumentLinkRequestBuilder().documentReference(" passport.pdf").build(), "documentReference",
        "must not start or end with a space"),
      Arguments.of(kycDocumentLinkRequestBuilder().operator(null).build(), "operator", "must not be blank"),
      Arguments.of(kycDocumentLinkRequestBuilder().operator("o".repeat(129)).build(), "operator",
        "size must be between 0 and 128"));
  }
}

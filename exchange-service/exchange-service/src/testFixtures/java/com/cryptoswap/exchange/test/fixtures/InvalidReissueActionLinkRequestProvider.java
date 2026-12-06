package com.cryptoswap.exchange.test.fixtures;

import com.cryptoswap.exchange.api.model.ReissueActionLinkRequest;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// An operator's reissue requests with one field at fault, and the error each field gets (#43).
public class InvalidReissueActionLinkRequestProvider implements ArgumentsProvider {

  private static final ReissueActionLinkRequest VALID = new ReissueActionLinkRequest(
    ReissueFixtures.SOME_REISSUE_EMAIL, ReissueFixtures.SOME_REISSUE_REASON);
  // 260 characters, each part within its own bound.
  private static final String TOO_LONG = "a".repeat(64) + "@" + ("b".repeat(63) + ".").repeat(3) + "com";

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(email(null), Map.of("email", List.of("must not be null"))),
      Arguments.of(email(""), Map.of("email", List.of("must be a well-formed email address"))),
      Arguments.of(email("guest@gmail"), Map.of("email", List.of("must be a well-formed email address"))),
      Arguments.of(email("guest@example.com, other@example.com"),
        Map.of("email", List.of("must be a well-formed email address"))),
      Arguments.of(email(TOO_LONG), Map.of("email", List.of("size must be between 0 and 254"))),
      Arguments.of(reason(null), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason(""), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("   "), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("a".repeat(256)), Map.of("reason", List.of("size must be between 0 and 255"))));
  }

  private static ReissueActionLinkRequest email(@Nullable String email) {
    return VALID.toBuilder().email(email).build();
  }

  private static ReissueActionLinkRequest reason(@Nullable String reason) {
    return VALID.toBuilder().reason(reason).build();
  }
}

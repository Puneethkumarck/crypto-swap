package com.cryptoswap.exchange.test.fixtures;

import com.cryptoswap.exchange.api.model.RetryUnassignedPostingRequest;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

public class InvalidRetryUnassignedPostingRequestProvider implements ArgumentsProvider {

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(reason(null), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason(""), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("   "), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("a".repeat(256)), Map.of("reason", List.of("size must be between 0 and 255"))));
  }

  private static RetryUnassignedPostingRequest reason(@Nullable String reason) {
    return RetryUnassignedPostingRequest.builder().reason(reason).build();
  }
}

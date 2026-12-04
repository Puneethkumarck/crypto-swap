package com.cryptoswap.exchange.test.fixtures;

import com.cryptoswap.exchange.api.model.ReturnUnassignedDepositRequest;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Return requests for an unassigned deposit with one field at fault, and the error each field gets (#44).
public class InvalidReturnUnassignedDepositRequestProvider implements ArgumentsProvider {

  private static final ReturnUnassignedDepositRequest VALID = new ReturnUnassignedDepositRequest(
    "bc1qsender0controller0test0return0z7y6x5w4v3", "Sender asked for it back");

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(destination(null), Map.of("destinationAddress", List.of("must not be blank"))),
      Arguments.of(destination("a".repeat(129)),
        Map.of("destinationAddress", List.of("size must be between 0 and 128"))),
      Arguments.of(destination("bc1q sender"), Map.of("destinationAddress", List.of("must have no whitespace"))),
      Arguments.of(reason(null), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason(""), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("   "), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("a".repeat(256)), Map.of("reason", List.of("size must be between 0 and 255"))));
  }

  private static ReturnUnassignedDepositRequest destination(@Nullable String destinationAddress) {
    return VALID.toBuilder().destinationAddress(destinationAddress).build();
  }

  private static ReturnUnassignedDepositRequest reason(@Nullable String reason) {
    return VALID.toBuilder().reason(reason).build();
  }
}

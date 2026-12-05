package com.cryptoswap.exchange.test.fixtures;

import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// An operator's Refund Address requests with one field at fault, and the error each field gets (#42).
public class InvalidSetRefundAddressRequestProvider implements ArgumentsProvider {

  private static final SetRefundAddressRequest VALID = new SetRefundAddressRequest(
    "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4", "Guest lost the link");

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(refundAddress(null), Map.of("refundAddress", List.of("must not be blank"))),
      Arguments.of(refundAddress(""), Map.of("refundAddress", List.of("must have no whitespace", "must not be blank"))),
      Arguments.of(refundAddress("   "),
        Map.of("refundAddress", List.of("must have no whitespace", "must not be blank"))),
      Arguments.of(refundAddress("a".repeat(129)),
        Map.of("refundAddress", List.of("size must be between 0 and 128"))),
      Arguments.of(refundAddress("bc1q sender"), Map.of("refundAddress", List.of("must have no whitespace"))),
      Arguments.of(reason(null), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason(""), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("   "), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("a".repeat(256)), Map.of("reason", List.of("size must be between 0 and 255"))));
  }

  private static SetRefundAddressRequest refundAddress(@Nullable String refundAddress) {
    return VALID.toBuilder().refundAddress(refundAddress).build();
  }

  private static SetRefundAddressRequest reason(@Nullable String reason) {
    return VALID.toBuilder().reason(reason).build();
  }
}

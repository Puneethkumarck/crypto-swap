package com.cryptoswap.exchange.test.fixtures;

import com.cryptoswap.exchange.api.model.HeldRefundAddressDecisionRequest;
import com.cryptoswap.exchange.api.model.HeldRefundAddressOutcome;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

public class InvalidHeldRefundAddressDecisionRequestProvider implements ArgumentsProvider {

  private static final HeldRefundAddressDecisionRequest VALID = new HeldRefundAddressDecisionRequest(
    HeldRefundAddressOutcome.RELEASE, "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4", "Ownership checked");

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(VALID.toBuilder().outcome(null).build(), Map.of("outcome", List.of("must not be null"))),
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

  private static HeldRefundAddressDecisionRequest refundAddress(@Nullable String refundAddress) {
    return VALID.toBuilder().refundAddress(refundAddress).build();
  }

  private static HeldRefundAddressDecisionRequest reason(@Nullable String reason) {
    return VALID.toBuilder().reason(reason).build();
  }
}

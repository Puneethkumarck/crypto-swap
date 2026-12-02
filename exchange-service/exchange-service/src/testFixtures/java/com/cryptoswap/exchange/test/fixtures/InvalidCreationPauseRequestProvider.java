package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_BTC_ETH;

import com.cryptoswap.exchange.api.model.CreationPauseRequest;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Pause and resume requests that break one rule, each with the field at fault and its messages. A reason
// that is not well-formed Unicode is tested apart: serialized, its lone surrogate does not survive.
public class InvalidCreationPauseRequestProvider implements ArgumentsProvider {

  public static final String ONE_PAIR_OR_ALL = "send and receive must both be given, for one pair, or both left out, for all pairs";

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(PAUSE_BTC_ETH.toBuilder().receive(null).build(), Map.of("onePairOrAll", List.of(ONE_PAIR_OR_ALL))),
      Arguments.of(PAUSE_BTC_ETH.toBuilder().send(null).build(), Map.of("onePairOrAll", List.of(ONE_PAIR_OR_ALL))),
      Arguments.of(PAUSE_BTC_ETH.toBuilder().reason(null).build(), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason(""), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("   "), Map.of("reason", List.of("must not be blank"))),
      Arguments.of(reason("a".repeat(256)), Map.of("reason", List.of("size must be between 0 and 255"))));
  }

  private static CreationPauseRequest reason(String reason) {
    return PAUSE_BTC_ETH.toBuilder().reason(reason).build();
  }
}

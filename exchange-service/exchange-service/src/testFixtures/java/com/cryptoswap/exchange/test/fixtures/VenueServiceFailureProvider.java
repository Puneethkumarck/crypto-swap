package com.cryptoswap.exchange.test.fixtures;

import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

public class VenueServiceFailureProvider implements ArgumentsProvider {

  public static final String FAILURE_BODY = "{\"code\":\"CSW-VEN-0500\",\"message\":\"Binance said no\"}";

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(Arguments.of(500, FAILURE_BODY), Arguments.of(502, FAILURE_BODY),
      Arguments.of(503, FAILURE_BODY));
  }
}

package com.cryptoswap.exchange.test.fixtures;

import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Amounts that are not a positive plain decimal: zero, a sign, letters, an exponent, grouping, a
// missing digit on either side of the point, spaces, two points, hex and a non-ASCII digit.
public class InvalidAmountProvider implements ArgumentsProvider {

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of("0", "0.000", "-1", "+1", "abc", "1e-3", "1E3", "1,5", ".5", "1.", "", " 1", "1 ", "1.2.3",
      "0x10", "\u0661").map(Arguments::of);
  }
}

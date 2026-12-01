package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.venue.api.model.VenueQuoteFixtures.UNSUPPORTED_PAIR_ERROR;

import com.cryptoswap.venue.api.model.ApiError;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// venue-service refusing a quote query with a 4xx: the HTTP status and the error it answers. Each
// error carries a code and message of venue-service's own, which no answer to a Guest may repeat.
public class VenueServiceRefusalProvider implements ArgumentsProvider {

  public static final ApiError UNPROCESSABLE_QUOTE_ERROR = new ApiError("CSW-VEN-0042", "Unprocessable Content",
    "venue-service could not process the quote query for BTC and ETH",
    new ApiError.Detail("https://errors.test/venue/CSW-VEN-0042", Map.of()));

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(Arguments.of(400, UNSUPPORTED_PAIR_ERROR), Arguments.of(422, UNPROCESSABLE_QUOTE_ERROR));
  }
}

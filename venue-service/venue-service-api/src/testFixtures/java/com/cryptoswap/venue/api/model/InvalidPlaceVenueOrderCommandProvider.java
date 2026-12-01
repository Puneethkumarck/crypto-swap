package com.cryptoswap.venue.api.model;

import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.placeVenueOrderCommandBuilder;

import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Each request that breaks the contract's constraints, with the field at fault and its message.
public class InvalidPlaceVenueOrderCommandProvider implements ArgumentsProvider {

  // The nulls are the point: they are what a publisher may send.
  @SuppressWarnings("NullAway")
  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(placeVenueOrderCommandBuilder().exchangeId(null).build(), "exchangeId", "must not be null"),
      Arguments.of(placeVenueOrderCommandBuilder().idempotencyReference(null).build(), "idempotencyReference",
        "must not be blank"),
      Arguments.of(placeVenueOrderCommandBuilder().idempotencyReference(" ").build(), "idempotencyReference",
        "must not be blank"),
      Arguments.of(placeVenueOrderCommandBuilder().idempotencyReference("r".repeat(65)).build(),
        "idempotencyReference", "size must be between 0 and 64"),
      Arguments.of(placeVenueOrderCommandBuilder().sendAsset(null).build(), "sendAsset", "must not be null"),
      Arguments.of(placeVenueOrderCommandBuilder().receiveAsset(null).build(), "receiveAsset", "must not be null"),
      Arguments.of(placeVenueOrderCommandBuilder().amount(null).build(), "amount", "must not be null"),
      Arguments.of(placeVenueOrderCommandBuilder().amount(BigDecimal.ZERO).build(), "amount",
        "must be greater than 0"),
      Arguments.of(placeVenueOrderCommandBuilder().amount(new BigDecimal("0.0000000000000000001")).build(), "amount",
        "numeric value out of bounds (<20 digits>.<18 digits> expected)"),
      Arguments.of(placeVenueOrderCommandBuilder().amount(new BigDecimal("1E+2147483647")).build(), "amount",
        "must be less than or equal to 100000000000000000000"));
  }
}

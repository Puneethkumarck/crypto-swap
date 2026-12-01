package com.cryptoswap.custody.api.model;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;

import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Each request that breaks the contract's constraints, with the field at fault and its message.
public class InvalidRequestTransferCommandProvider implements ArgumentsProvider {

  // The nulls are the point: they are what a publisher may send.
  @SuppressWarnings("NullAway")
  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(requestTransferCommandBuilder().idempotencyReference(null).build(), "idempotencyReference",
        "must not be blank"),
      Arguments.of(requestTransferCommandBuilder().idempotencyReference(" ").build(), "idempotencyReference",
        "must not be blank"),
      Arguments.of(requestTransferCommandBuilder().idempotencyReference("r".repeat(65)).build(),
        "idempotencyReference", "size must be between 0 and 64"),
      Arguments.of(requestTransferCommandBuilder().purpose(null).build(), "purpose", "must not be null"),
      Arguments.of(requestTransferCommandBuilder().asset(null).build(), "asset", "must not be null"),
      Arguments.of(requestTransferCommandBuilder().amount(null).build(), "amount", "must not be null"),
      Arguments.of(requestTransferCommandBuilder().amount(BigDecimal.ZERO).build(), "amount",
        "must be greater than 0"),
      Arguments.of(requestTransferCommandBuilder().amount(new BigDecimal("0.0000000000000000001")).build(), "amount",
        "numeric value out of bounds (<20 digits>.<18 digits> expected)"),
      Arguments.of(requestTransferCommandBuilder().amount(new BigDecimal("1E+2147483647")).build(), "amount",
        "must be less than or equal to 100000000000000000000"),
      Arguments.of(requestTransferCommandBuilder().destinationAddress("").build(), "destinationAddress",
        "size must be between 1 and 128"),
      Arguments.of(requestTransferCommandBuilder().depositTransferId("").build(), "depositTransferId",
        "size must be between 1 and 128"),
      Arguments.of(requestTransferCommandBuilder().depositAddress("").build(), "depositAddress",
        "size must be between 1 and 128"));
  }
}

package com.cryptoswap.venue.api.model;

import static com.cryptoswap.venue.api.model.WithdrawalContractFixtures.withdrawCommandBuilder;

import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.support.ParameterDeclarations;

// Each request that breaks the contract's constraints, with the field at fault and its message.
public class InvalidWithdrawCommandProvider implements ArgumentsProvider {

  private static final String ADDRESS_MESSAGE = "must match \"" + WithdrawCommand.ADDRESS + "\"";

  // The nulls are the point: they are what a publisher may send.
  @SuppressWarnings("NullAway")
  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return Stream.of(
      Arguments.of(withdrawCommandBuilder().exchangeId(null).build(), "exchangeId", "must not be null"),
      Arguments.of(withdrawCommandBuilder().idempotencyReference(null).build(), "idempotencyReference",
        "must not be blank"),
      Arguments.of(withdrawCommandBuilder().idempotencyReference(" ").build(), "idempotencyReference",
        "must not be blank"),
      Arguments.of(withdrawCommandBuilder().idempotencyReference("r".repeat(65)).build(), "idempotencyReference",
        "size must be between 0 and 64"),
      Arguments.of(withdrawCommandBuilder().asset(null).build(), "asset", "must not be null"),
      Arguments.of(withdrawCommandBuilder().amount(null).build(), "amount", "must not be null"),
      Arguments.of(withdrawCommandBuilder().amount(BigDecimal.ZERO).build(), "amount", "must be greater than 0"),
      Arguments.of(withdrawCommandBuilder().amount(new BigDecimal("0.0000000000000000001")).build(), "amount",
        "numeric value out of bounds (<20 digits>.<18 digits> expected)"),
      Arguments.of(withdrawCommandBuilder().amount(new BigDecimal("1E+2147483647")).build(), "amount",
        "must be less than or equal to 100000000000000000000"),
      Arguments.of(withdrawCommandBuilder().address(null).build(), "address", "must not be null"),
      Arguments.of(withdrawCommandBuilder().address("").build(), "address", ADDRESS_MESSAGE),
      Arguments.of(withdrawCommandBuilder().address("a".repeat(129)).build(), "address", ADDRESS_MESSAGE),
      Arguments.of(withdrawCommandBuilder().address("0x5290 8400").build(), "address", ADDRESS_MESSAGE),
      Arguments.of(withdrawCommandBuilder().address("0x5290\n8400").build(), "address", ADDRESS_MESSAGE),
      Arguments.of(withdrawCommandBuilder().address("0x5290é8400").build(), "address", ADDRESS_MESSAGE),
      Arguments.of(withdrawCommandBuilder().address("0x5290\ud8008400").build(), "address", ADDRESS_MESSAGE));
  }
}

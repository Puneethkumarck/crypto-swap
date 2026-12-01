package com.cryptoswap.venue.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WatchDepositCommandTest {

  private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
  private static final UUID EXCHANGE_ID = UUID.fromString("0b8d3f0e-6a3c-4c41-9d2f-7c1d2a5e9f10");
  private static final String HASH = "0x5c504ed432cb51138bcf09aa5e8a410dd4a1e204ef84bfed1be16dfba1b22060";

  @Test
  void shouldAcceptACompleteCommand() {
    // when
    var violations = VALIDATOR.validate(new WatchDepositCommand(EXCHANGE_ID, "sweep-1", Asset.ETH, HASH));

    // then
    assertThat(violations).isEmpty();
  }

  @Test
  void shouldRefuseAMissingOrOversizedField() {
    // when
    var violations = VALIDATOR.validate(new WatchDepositCommand(null, "r".repeat(65), null, " "));

    // then
    assertThat(violations.stream().map(ConstraintViolation::getPropertyPath).map(Object::toString))
      .containsExactlyInAnyOrder("exchangeId", "idempotencyReference", "asset", "transactionHash");
  }

  @Test
  void shouldAcceptABitcoinHashWithNoPrefix() {
    // when
    var violations = VALIDATOR.validate(new WatchDepositCommand(EXCHANGE_ID, "sweep-1", Asset.BTC, "Ab".repeat(32)));

    // then
    assertThat(violations).isEmpty();
  }

  // Binance refuses a malformed txId, which would stop every poll at that watch.
  @ParameterizedTest
  @ValueSource(strings = {"0x", "ab", "0xzz5c504ed432cb51138bcf09aa5e8a410dd4a1e204ef84bfed1be16dfba1b220",
    "0x5c504ed432cb51138bcf09aa5e8a410dd4a1e204ef84bfed1be16dfba1b220601",
    "0x5c50 ed432cb51138bcf09aa5e8a410dd4a1e204ef84bfed1be16dfba1b22060"})
  void shouldRefuseAHashThatIsNot64HexadecimalDigits(String hash) {
    // when
    var violations = VALIDATOR.validate(new WatchDepositCommand(EXCHANGE_ID, "sweep-1", Asset.ETH, hash));

    // then
    assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
      .containsExactly("transactionHash");
  }
}

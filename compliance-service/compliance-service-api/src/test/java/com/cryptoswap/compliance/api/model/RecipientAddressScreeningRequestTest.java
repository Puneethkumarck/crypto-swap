package com.cryptoswap.compliance.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class RecipientAddressScreeningRequestTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = FACTORY.getValidator();
  private static final UUID EXCHANGE_ID = UUID.fromString("5b0c6a3e-8d0f-4f5e-9a51-2a8f6c3d7e10");

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @Test
  void shouldAcceptACompleteRequest() {
    // given
    var request = new RecipientAddressScreeningRequest(EXCHANGE_ID, Asset.BTC,
      "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq");

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldRequireAnExchangeIdAnAssetAndAnAddress() {
    // given
    var request = new RecipientAddressScreeningRequest(null, null, " ");

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of(
      "exchangeId", "must not be null",
      "asset", "must not be null",
      "address", "must not be blank"));
  }

  @Test
  void shouldRefuseAnAddressLongerThan128Characters() {
    // given
    var request = new RecipientAddressScreeningRequest(EXCHANGE_ID, Asset.ETH, "a".repeat(129));

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of("address", "size must be between 0 and 128"));
  }

  private static Map<String, String> violationsOf(RecipientAddressScreeningRequest request) {
    return VALIDATOR.validate(request).stream()
      .collect(Collectors.toMap(violation -> violation.getPropertyPath().toString(),
        ConstraintViolation::getMessage));
  }
}

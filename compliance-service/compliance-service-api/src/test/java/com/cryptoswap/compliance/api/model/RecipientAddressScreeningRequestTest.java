package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_DEPOSIT_ADDRESS_SCREENING_REQUEST;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.CsvSource;

class RecipientAddressScreeningRequestTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = FACTORY.getValidator();

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @Test
  void shouldAcceptACompleteRequest() {
    // when
    var actual = violationsOf(SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptARequestNamingAnUnassignedDepositInsteadOfAnExchange() {
    // when
    var actual = violationsOf(SOME_DEPOSIT_ADDRESS_SCREENING_REQUEST);

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({
    "BTC, 1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa",
    "BTC, 3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy",
    "BTC, bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
    "BTC, BC1QAR0SRRR7XFKVY5L643LYDNW9RE59GTZZWF5MDQ",
    "BTC, bc1p5d7rjq7g6rdk2yhzks9smlaqtedr4dekq08ge8ztwac72sfr9rusxg3297",
    "ETH, 0x94f1b9b64e2932f6a2db338f616844400cd58e8a",
    "USDC, 0x52908400098527886E0F7030069857D2E4169EE7",
    "USDT, 0xde709f2102306220921060314715629080e2fb77"})
  void shouldAcceptAnAddressOnTheNetworkOfItsAsset(Asset asset, String address) {
    // given
    var request = SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST.toBuilder().asset(asset).address(address).build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidRecipientAddressScreeningRequestProvider.class)
  void shouldRefuseAnInvalidRequest(RecipientAddressScreeningRequest request, String field, String message) {
    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of(field, message));
  }

  private static Map<String, String> violationsOf(RecipientAddressScreeningRequest request) {
    return VALIDATOR.validate(request).stream()
      .collect(Collectors.toMap(violation -> violation.getPropertyPath().toString(),
        ConstraintViolation::getMessage));
  }
}

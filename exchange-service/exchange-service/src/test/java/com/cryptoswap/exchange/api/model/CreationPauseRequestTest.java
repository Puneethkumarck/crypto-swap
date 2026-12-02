package com.cryptoswap.exchange.api.model;

import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_ALL;
import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_BTC_ETH;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.test.fixtures.InvalidCreationPauseRequestProvider;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class CreationPauseRequestTest {

  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void shouldAcceptOnePair() {
    // when
    var actual = validator.validate(PAUSE_BTC_ETH);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAllPairs() {
    // when
    var actual = validator.validate(PAUSE_ALL);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAReasonOfTwoHundredFiftyFiveCharacters() {
    // when
    var actual = validator.validate(PAUSE_BTC_ETH.toBuilder().reason("a".repeat(255)).build());

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldRefuseAReasonThatIsNotWellFormedUnicode() {
    // when
    var actual = validator.validate(PAUSE_BTC_ETH.toBuilder().reason("Venue \ud800 outage").build()).stream()
      .map(violation -> violation.getPropertyPath() + " " + violation.getMessage()).toList();

    // then
    assertThat(actual).containsExactly("reason must be well-formed Unicode");
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidCreationPauseRequestProvider.class)
  void shouldRefuseTheFieldAtFault(CreationPauseRequest request, Map<String, List<String>> errors) {
    // when
    var actual = validator.validate(request).stream().collect(Collectors.groupingBy(
      violation -> violation.getPropertyPath().toString(),
      Collectors.collectingAndThen(Collectors.mapping(ConstraintViolation::getMessage, Collectors.toList()),
        messages -> messages.stream().sorted().toList())));

    // then
    assertThat(actual).isEqualTo(errors);
  }
}

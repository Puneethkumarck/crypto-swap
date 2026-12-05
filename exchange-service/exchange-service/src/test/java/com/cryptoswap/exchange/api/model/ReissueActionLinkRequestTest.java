package com.cryptoswap.exchange.api.model;

import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_REASON;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.test.fixtures.InvalidReissueActionLinkRequestProvider;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class ReissueActionLinkRequestTest {

  private static final ReissueActionLinkRequest WHOLE = new ReissueActionLinkRequest(SOME_REISSUE_EMAIL,
    SOME_REISSUE_REASON);

  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void shouldAcceptAWholeRequest() {
    // when
    var actual = validator.validate(WHOLE);

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidReissueActionLinkRequestProvider.class)
  void shouldRefuseTheFieldAtFault(ReissueActionLinkRequest request, Map<String, List<String>> errors) {
    // when
    var actual = validator.validate(request).stream().collect(Collectors.groupingBy(
      violation -> violation.getPropertyPath().toString(),
      Collectors.collectingAndThen(Collectors.mapping(ConstraintViolation::getMessage, Collectors.toList()),
        messages -> messages.stream().sorted().toList())));

    // then
    assertThat(actual).isEqualTo(errors);
  }

  @Test
  void shouldNeverPrintTheAddress() {
    // when
    var actual = WHOLE.toString();

    // then
    assertThat(actual).doesNotContain(SOME_REISSUE_EMAIL);
  }
}

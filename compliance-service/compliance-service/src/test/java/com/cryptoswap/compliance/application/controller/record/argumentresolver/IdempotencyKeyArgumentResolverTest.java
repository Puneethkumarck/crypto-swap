package com.cryptoswap.compliance.application.controller.record.argumentresolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.api.model.IdempotencyKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.context.request.ServletWebRequest;

class IdempotencyKeyArgumentResolverTest {

  private record Support(boolean annotated, boolean plain) {
  }

  private final IdempotencyKeyArgumentResolver resolver = new IdempotencyKeyArgumentResolver();

  // Only read by reflection: the tests take its parameters, so nothing calls it.
  @SuppressWarnings("unused")
  void route(@IdempotencyKeyHeader String idempotencyKey, String other) {
  }

  private static MethodParameter parameter(int index) throws NoSuchMethodException {
    return new MethodParameter(IdempotencyKeyArgumentResolverTest.class
      .getDeclaredMethod("route", String.class, String.class), index);
  }

  private static ServletWebRequest requestWithKey(String key) {
    var request = new MockHttpServletRequest();
    if (key != null) {
      request.addHeader(IdempotencyKey.HEADER, key);
    }
    return new ServletWebRequest(request);
  }

  @Test
  void shouldSupportOnlyAnAnnotatedParameter() throws Exception {
    // when
    var actual = new Support(resolver.supportsParameter(parameter(0)), resolver.supportsParameter(parameter(1)));

    // then
    assertThat(actual).isEqualTo(new Support(true, false));
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "VERIFYING-1", "abcdefghij-abcdefghij-abcdefghij-abc"})
  void shouldResolveTheKeyOfTheHeader(String key) throws Exception {
    // when
    var actual = resolver.resolveArgument(parameter(0), null, requestWithKey(key), null);

    // then
    assertThat(actual).isEqualTo(key);
  }

  @Test
  void shouldRefuseARequestWithoutTheHeader() throws Exception {
    // when
    var thrown = catchThrowable(() -> resolver.resolveArgument(parameter(0), null, requestWithKey(null), null));

    // then
    assertThat(thrown).isInstanceOfSatisfying(MissingRequestHeaderException.class,
      missing -> assertThat(missing.getHeaderName()).isEqualTo(IdempotencyKey.HEADER));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "ab", "abcdefghij-abcdefghij-abcdefghij-abcd", "review 1", "révision-1"})
  void shouldRefuseAKeyThatIsNotThreeToThirtySixVisibleAsciiCharacters(String key) throws Exception {
    // when
    var thrown = catchThrowable(() -> resolver.resolveArgument(parameter(0), null, requestWithKey(key), null));

    // then
    assertThat(thrown).isInstanceOf(InvalidIdempotencyKeyException.class)
      .hasMessage("Idempotency-Key " + IdempotencyKey.MESSAGE);
  }
}

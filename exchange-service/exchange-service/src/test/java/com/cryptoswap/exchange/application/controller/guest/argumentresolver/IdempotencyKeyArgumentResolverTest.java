package com.cryptoswap.exchange.application.controller.guest.argumentresolver;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.domain.exceptions.InvalidIdempotencyKeyException;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.context.request.ServletWebRequest;

class IdempotencyKeyArgumentResolverTest {

  private final IdempotencyKeyArgumentResolver resolver = new IdempotencyKeyArgumentResolver();
  private final MockHttpServletRequest request = new MockHttpServletRequest();

  // A route's parameters: the marked key, an unmarked key and a marked parameter of another type.
  @SuppressWarnings("unused")
  static class Route {

    void create(@IdempotencyKeyHeader IdempotencyKey marked, IdempotencyKey unmarked,
      @IdempotencyKeyHeader String text) {
    }
  }

  private static final MethodParameter MARKED = parameter(0);

  @Test
  void shouldSupportOnlyAMarkedIdempotencyKey() {
    // when
    var actual = new boolean[]{resolver.supportsParameter(MARKED), resolver.supportsParameter(parameter(1)),
      resolver.supportsParameter(parameter(2))};

    // then
    assertThat(actual).containsExactly(true, false, false);
  }

  @Test
  void shouldReadTheKeyFromTheHeader() throws Exception {
    // given
    request.addHeader(GuestRoutes.IDEMPOTENCY_KEY_HEADER, SOME_IDEMPOTENCY_KEY.value().toString());

    // when
    var actual = resolver.resolveArgument(MARKED, null, new ServletWebRequest(request), null);

    // then
    assertThat(actual).isEqualTo(SOME_IDEMPOTENCY_KEY);
  }

  @ParameterizedTest
  @ValueSource(strings = {"not-a-uuid", "c232ab00-9414-11ec-b3c8-9f6bdeced846"})
  void shouldRefuseAKeyThatIsNotARandomUuid(String key) {
    // given
    request.addHeader(GuestRoutes.IDEMPOTENCY_KEY_HEADER, key);

    // when / then
    assertThatThrownBy(() -> resolver.resolveArgument(MARKED, null, new ServletWebRequest(request), null))
      .isInstanceOf(InvalidIdempotencyKeyException.class)
      .hasMessage("The Idempotency-Key header must be a random (version 4) UUID");
  }

  @Test
  void shouldRefuseAMissingHeaderAsSpringDoes() {
    // when / then
    assertThatThrownBy(() -> resolver.resolveArgument(MARKED, null, new ServletWebRequest(request), null))
      .isInstanceOf(MissingRequestHeaderException.class)
      .hasMessageContaining("Required request header 'Idempotency-Key'");
  }

  private static MethodParameter parameter(int index) {
    try {
      return new MethodParameter(Route.class.getDeclaredMethod("create", IdempotencyKey.class, IdempotencyKey.class,
        String.class), index);
    } catch (NoSuchMethodException e) {
      throw new IllegalStateException(e);
    }
  }
}

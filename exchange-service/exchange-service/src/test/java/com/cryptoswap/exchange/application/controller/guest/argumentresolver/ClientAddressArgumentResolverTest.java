package com.cryptoswap.exchange.application.controller.guest.argumentresolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.domain.creationlimit.model.core.ClientAddress;
import com.cryptoswap.exchange.domain.exceptions.InvalidClientAddressException;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.context.request.ServletWebRequest;

class ClientAddressArgumentResolverTest {

  private final ClientAddressArgumentResolver resolver = new ClientAddressArgumentResolver();
  private final MockHttpServletRequest request = new MockHttpServletRequest();

  // A route's parameters: the marked address, an unmarked address and a marked parameter of another type.
  @SuppressWarnings("unused")
  static class Route {

    void create(@ClientAddressHeader ClientAddress marked, ClientAddress unmarked, @ClientAddressHeader String text) {
    }
  }

  private static final MethodParameter MARKED = parameter(0);

  @Test
  void shouldSupportAMarkedClientAddress() {
    // when
    var actual = resolver.supportsParameter(MARKED);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldNotSupportAnUnmarkedClientAddress() {
    // when
    var actual = resolver.supportsParameter(parameter(1));

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldNotSupportAMarkedParameterOfAnotherType() {
    // when
    var actual = resolver.supportsParameter(parameter(2));

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldReadTheAddressFromTheHeader() throws Exception {
    // given
    request.addHeader(GuestRoutes.CLIENT_IP_HEADER, "198.51.100.4");

    // when
    var actual = resolver.resolveArgument(MARKED, null, new ServletWebRequest(request), null);

    // then
    assertThat(actual).isEqualTo(ClientAddress.parse("198.51.100.4"));
  }

  @Test
  void shouldIgnoreForwardedHeadersAndTheRemoteAddress() throws Exception {
    // given
    request.addHeader(GuestRoutes.CLIENT_IP_HEADER, "198.51.100.4");
    request.addHeader("X-Forwarded-For", "203.0.113.7");
    request.addHeader("Forwarded", "for=203.0.113.8");
    request.setRemoteAddr("10.0.0.1");

    // when
    var actual = resolver.resolveArgument(MARKED, null, new ServletWebRequest(request), null);

    // then
    assertThat(actual).isEqualTo(ClientAddress.parse("198.51.100.4"));
  }

  @Test
  void shouldRefuseAMissingHeaderWhateverElseTheRequestCarries() {
    // given
    request.addHeader("X-Forwarded-For", "203.0.113.7");
    request.setRemoteAddr("10.0.0.1");

    // when / then
    assertThatThrownBy(() -> resolver.resolveArgument(MARKED, null, new ServletWebRequest(request), null))
      .isInstanceOf(MissingRequestHeaderException.class)
      .hasMessageContaining("Required request header 'X-Client-IP'");
  }

  @Test
  void shouldRefuseTheHeaderSentTwice() {
    // given
    request.addHeader(GuestRoutes.CLIENT_IP_HEADER, "198.51.100.4");
    request.addHeader(GuestRoutes.CLIENT_IP_HEADER, "203.0.113.7");

    // when / then
    assertThatThrownBy(() -> resolver.resolveArgument(MARKED, null, new ServletWebRequest(request), null))
      .isInstanceOf(InvalidClientAddressException.class);
  }

  private static MethodParameter parameter(int index) {
    try {
      return new MethodParameter(Route.class.getDeclaredMethod("create", ClientAddress.class, ClientAddress.class,
        String.class), index);
    } catch (NoSuchMethodException e) {
      throw new IllegalStateException(e);
    }
  }
}

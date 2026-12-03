package com.cryptoswap.exchange.application.controller.ops.argumentresolver;

import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.domain.exceptions.InvalidIdempotencyKeyException;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

// The Idempotency-Key header of an operator's irreversible action (Coding standard, REST controllers; Architecture
// standard, Idempotency keys): required, and 3 to 36 visible ASCII characters, or refused with a 400. A Guest's key
// is a random UUID instead (ADR-0012). A missing header is answered as Spring's own missing header.
public class OperatorIdempotencyKeyArgumentResolver implements HandlerMethodArgumentResolver {

  private static final Pattern VISIBLE_ASCII = Pattern.compile("\\p{Graph}{3,36}");

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.hasParameterAnnotation(OperatorIdempotencyKeyHeader.class)
      && String.class.equals(parameter.getParameterType());
  }

  @Override
  public String resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
    NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) throws MissingRequestHeaderException {
    var key = webRequest.getHeader(GuestRoutes.IDEMPOTENCY_KEY_HEADER);
    if (key == null) {
      throw new MissingRequestHeaderException(GuestRoutes.IDEMPOTENCY_KEY_HEADER, parameter);
    }
    if (!VISIBLE_ASCII.matcher(key).matches()) {
      throw InvalidIdempotencyKeyException.notVisibleAscii();
    }
    return key;
  }
}

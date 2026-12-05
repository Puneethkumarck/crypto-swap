package com.cryptoswap.exchange.application.controller.guest.argumentresolver;

import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

// The Idempotency-Key header of a Guest's creation or Refund Address (Coding standard, REST controllers): required,
// and a random (version 4) UUID (ADR-0012), or IdempotencyKey.parse refuses it with a 400. A missing header is
// answered as Spring's own missing header.
public class IdempotencyKeyArgumentResolver implements HandlerMethodArgumentResolver {

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.hasParameterAnnotation(IdempotencyKeyHeader.class)
      && IdempotencyKey.class.equals(parameter.getParameterType());
  }

  @Override
  public IdempotencyKey resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
    NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) throws MissingRequestHeaderException {
    var key = webRequest.getHeader(GuestRoutes.IDEMPOTENCY_KEY_HEADER);
    if (key == null) {
      throw new MissingRequestHeaderException(GuestRoutes.IDEMPOTENCY_KEY_HEADER, parameter);
    }
    return IdempotencyKey.parse(key);
  }
}

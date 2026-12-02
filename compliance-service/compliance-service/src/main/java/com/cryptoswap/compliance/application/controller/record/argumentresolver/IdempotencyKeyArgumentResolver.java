package com.cryptoswap.compliance.application.controller.record.argumentresolver;

import com.cryptoswap.compliance.api.model.IdempotencyKey;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

// The Idempotency-Key header of a review route (Coding standard, REST controllers): required, and 3 to 36 visible
// ASCII characters, so no space a proxy could trim. A missing header is answered as Spring's own missing header.
public class IdempotencyKeyArgumentResolver implements HandlerMethodArgumentResolver {

  private static final Pattern VALID = Pattern.compile(IdempotencyKey.PATTERN);

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.hasParameterAnnotation(IdempotencyKeyHeader.class)
      && String.class.equals(parameter.getParameterType());
  }

  @Override
  public String resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
    NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) throws MissingRequestHeaderException {
    var key = webRequest.getHeader(IdempotencyKey.HEADER);
    if (key == null) {
      throw new MissingRequestHeaderException(IdempotencyKey.HEADER, parameter);
    }
    if (!VALID.matcher(key).matches()) {
      throw InvalidIdempotencyKeyException.ofHeader();
    }
    return key;
  }
}

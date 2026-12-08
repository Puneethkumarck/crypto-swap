package com.cryptoswap.exchange.application.controller.guest.argumentresolver;

import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.domain.creationlimit.model.core.ClientAddress;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

public class ClientAddressArgumentResolver implements HandlerMethodArgumentResolver {

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.hasParameterAnnotation(ClientAddressHeader.class)
      && ClientAddress.class.equals(parameter.getParameterType());
  }

  @Override
  public ClientAddress resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
    NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) throws MissingRequestHeaderException {
    var values = webRequest.getHeaderValues(GuestRoutes.CLIENT_IP_HEADER);
    if (values == null || values.length == 0) {
      throw new MissingRequestHeaderException(GuestRoutes.CLIENT_IP_HEADER, parameter);
    }
    return ClientAddress.parse(values.length == 1 ? values[0] : String.join(",", values));
  }
}

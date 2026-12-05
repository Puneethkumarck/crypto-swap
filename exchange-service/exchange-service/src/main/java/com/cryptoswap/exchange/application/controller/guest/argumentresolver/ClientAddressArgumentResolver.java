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

// The address a Guest's creation came from, read from the X-Client-IP header the ingress sets and from nothing else:
// not X-Forwarded-For or Forwarded, which a client can send, and not the connection's remote address, which is the
// ingress's (ADR-0027). A missing header is answered as Spring's own missing header; a value that is not one IP
// address is refused by ClientAddress.parse with a 400 that does not repeat it. Being an argument resolver keeps the
// header out of the guest OpenAPI document: the browser never sends it.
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
    // A header sent twice is two addresses, not one.
    return ClientAddress.parse(values.length == 1 ? values[0] : String.join(",", values));
  }
}

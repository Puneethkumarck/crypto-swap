package com.cryptoswap.exchange.application.controller;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.application.config.ApiProperties;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

// Builds every error body the service answers with, each linked to the documentation of its code.
@Component
public class ApiErrors {

  private final String errorDocsUrl;

  public ApiErrors(ApiProperties properties) {
    this.errorDocsUrl = properties.errorDocsUrl().replaceAll("/+$", "");
  }

  public ApiError of(String code, HttpStatus status, String message) {
    return of(code, status, message, Map.of());
  }

  // errors names each field at fault with its messages (Coding standard, global exception handler).
  public ApiError of(String code, HttpStatus status, String message, Map<String, List<String>> errors) {
    return new ApiError(code, status.getReasonPhrase(), message,
      new ApiError.Detail(errorDocsUrl + "/" + code, errors));
  }
}

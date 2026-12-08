package com.cryptoswap.exchange.application.controller;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.application.config.ApiProperties;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ApiErrors {

  private final String errorDocsUrl;

  public ApiErrors(ApiProperties properties) {
    this.errorDocsUrl = properties.errorDocsUrl().replaceAll("/+$", "");
  }

  public ApiError of(String code, HttpStatus status, String message) {
    return of(code, status, message, Map.of());
  }

  public ApiError of(String code, HttpStatus status, String message, Map<String, List<String>> errors) {
    return new ApiError(code, status.getReasonPhrase(), message,
      new ApiError.Detail(errorDocsUrl + "/" + code, errors));
  }
}

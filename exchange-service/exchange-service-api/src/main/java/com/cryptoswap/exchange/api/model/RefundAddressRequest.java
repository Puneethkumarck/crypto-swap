package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Builder(toBuilder = true)
public record RefundAddressRequest(
  @NotBlank @Size(max = 128) String refundAddress,
  @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{43,128}") String actionSecret) {

  @Override
  public String toString() {
    return "RefundAddressRequest[hidden]";
  }
}

package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// A Guest's Refund Address for an Exchange in Refund Pending (#31), with the action secret its browser made at
// creation, which proves the Guest may act on the Exchange (ADR-0009). The address takes back the send Asset.
@Builder(toBuilder = true)
public record RefundAddressRequest(
  @NotBlank @Size(max = 128) String refundAddress,
  @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{43,128}") String actionSecret) {

  // Neither the action secret nor the address, so a log line cannot carry them.
  @Override
  public String toString() {
    return "RefundAddressRequest[hidden]";
  }
}

package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@Builder(toBuilder = true)
public record ApprovalRequest(
  @NotNull ApprovalDecision answer,
  @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{43,128}") String actionSecret) {

  @Override
  public String toString() {
    return "ApprovalRequest[answer=" + answer + ", actionSecret=hidden]";
  }
}

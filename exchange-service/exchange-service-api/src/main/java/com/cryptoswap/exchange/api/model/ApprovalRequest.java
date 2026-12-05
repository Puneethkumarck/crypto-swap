package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

// A Guest's answer to the new Estimate of an Exchange in Awaiting Approval (#32), with the action secret its browser
// made at creation, which proves the Guest may act on the Exchange (ADR-0009).
@Builder(toBuilder = true)
public record ApprovalRequest(
  @NotNull ApprovalDecision answer,
  @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{43,128}") String actionSecret) {

  // Not the action secret, so a log line cannot carry it.
  @Override
  public String toString() {
    return "ApprovalRequest[answer=" + answer + ", actionSecret=hidden]";
  }
}

package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true)
public record CreateExchangeRequest(
  @NotNull Asset send,
  @NotNull Asset receive,
  @NotNull Side side,
  @NotBlank @Size(max = 64) String amount,
  @NotBlank @Size(max = 128) String recipientAddress,
  @Nullable @Size(min = 1, max = 128) String refundAddress,
  @Nullable @Pattern(regexp = EMAIL_PATTERN, message = NOT_AN_EMAIL) @Size(min = 1, max = 254) String email,
  @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{43,128}") String actionSecret) {

  public static final String EMAIL_PATTERN = "(?=[^@]{1,64}@)[A-Za-z0-9!#$%&'*+/=?^_{|}~-]+"
    + "(?:\\.[A-Za-z0-9!#$%&'*+/=?^_{|}~-]+)*@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,63}";
  public static final String NOT_AN_EMAIL = "must be a well-formed email address";

  @Override
  public String toString() {
    return "CreateExchangeRequest[send=%s, receive=%s, side=%s, amount=%s]".formatted(send, receive, side, amount);
  }
}

package com.cryptoswap.exchange.domain.notice.model.core;

import java.util.Objects;

// One plain text email to a Guest (#41). Its recipient and text, which can hold an action token, are never printed.
public record Email(String to, String subject, String text) {

  public Email {
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(text, "text");
  }

  @Override
  public String toString() {
    return "Email[to=hidden, subject=%s, text=hidden]".formatted(subject);
  }
}

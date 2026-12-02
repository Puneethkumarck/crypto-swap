package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import lombok.Builder;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

// A Guest's request to create an Exchange, checked for shape at the edge. The action secret is
// already a hash here.
@Builder(toBuilder = true)
public record CreateExchange(
  Channel channel,
  IdempotencyKey idempotencyKey,
  Pair pair,
  EnteredAmount entered,
  String recipientAddress,
  @Nullable String refundAddress,
  @Nullable String email,
  ActionSecretHash actionSecretHash) {

  public CreateExchange {
    Objects.requireNonNull(channel, "channel");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(pair, "pair");
    Objects.requireNonNull(entered, "entered");
    Objects.requireNonNull(recipientAddress, "recipientAddress");
    Objects.requireNonNull(actionSecretHash, "actionSecretHash");
  }

  // The SHA-256 of every field a Guest sends, so a repeated key can be told to carry the same
  // request. Each field is prefixed with its length, and an absent one is marked apart from an empty
  // one, so no two requests give the same text. The amount is compared by value (0.50 BTC is 0.5 BTC).
  public String payloadHash() {
    var canonical = Arrays.asList(pair.send().name(), pair.receive().name(), entered.side().name(),
      entered.amount().toPlainString(), recipientAddress, refundAddress, email, actionSecretHash.value())
      .stream()
      .map(field -> field == null ? "-" : field.length() + ":" + field)
      .collect(Collectors.joining("|"));
    return Sha256.hex(canonical);
  }
}

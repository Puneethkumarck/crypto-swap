package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import lombok.Builder;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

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

  public String payloadHash() {
    var canonical = Arrays.asList(pair.send().name(), pair.receive().name(), entered.side().name(),
      entered.amount().toPlainString(), recipientAddress, refundAddress, email, actionSecretHash.value())
      .stream()
      .map(field -> field == null ? "-" : field.length() + ":" + field)
      .collect(Collectors.joining("|"));
    return Sha256.hex(canonical);
  }
}

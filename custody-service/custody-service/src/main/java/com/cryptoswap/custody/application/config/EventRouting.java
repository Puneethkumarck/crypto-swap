package com.cryptoswap.custody.application.config;

import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Where each contract travels, by the contract class's simple name. inbound: the topic a consumed
// contract is read from; the bindings read their destinations from it. outbound: the route a
// published contract is sent on. Every route is a Kafka topic: v1 uses no SQS or SNS (ADR-0014).
// A missing or blank entry fails at start-up.
@Validated
@ConfigurationProperties("application.event-routing")
public record EventRouting(
  @NotEmpty Map<String, @NotBlank String> inbound,
  @NotEmpty Map<String, @NotNull @Valid Route> outbound) {

  public EventRouting {
    inbound = Map.copyOf(inbound);
    outbound = Map.copyOf(outbound);
  }

  public Route outputFor(Class<?> type) {
    var route = outbound.get(type.getSimpleName());
    if (route == null) {
      throw new IllegalArgumentException("No outbound route for " + type.getSimpleName());
    }
    return route;
  }

  public enum Channel {
    KAFKA
  }

  public record Route(@NotNull Channel channel, @NotBlank String destination) {
  }
}

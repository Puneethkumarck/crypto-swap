package com.cryptoswap.venue.application.config;

import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Where each contract travels. inbound: the topic each consumed contract is read from, by the contract's
// simple name; the bindings read their destinations from it. outbound: the route each published contract
// is sent on, by the contract's simple name. Every route is Kafka (ADR-0014). A missing or blank entry
// fails at start-up.
@Validated
@ConfigurationProperties("application.event-routing")
public record EventRouting(
  @NotEmpty Map<String, @NotBlank String> inbound,
  @NotEmpty Map<String, @NotNull @Valid Route> outbound) {

  public enum Channel {
    KAFKA
  }

  public record Route(@NotNull Channel channel, @NotBlank String destination) {
  }

  public Route outputFor(Class<?> type) {
    var route = outbound.get(type.getSimpleName());
    if (route == null) {
      throw new IllegalArgumentException("No outbound route for " + type.getSimpleName());
    }
    return route;
  }
}

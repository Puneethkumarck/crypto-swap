package com.cryptoswap.compliance.application.config;

import java.util.Map;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// The topics the service consumes (inbound, by listener name) and publishes to (outbound, by the simple name of the
// contract class). Every route is Kafka (ADR-0014). partitions is the partition count of the topics the service
// declares; a consumed topic's dead-letter topic has as many.
@ConfigurationProperties("application.event-routing")
public record EventRouting(
  @DefaultValue("3") int partitions,
  Map<String, String> inbound,
  Map<String, Route> outbound) {

  public static final String DEAD_LETTER_SUFFIX = "-dlt";

  public EventRouting {
    inbound = Map.copyOf(inbound);
    outbound = Map.copyOf(outbound);
  }

  public Route outputFor(Class<?> type) {
    var route = outbound.get(type.getSimpleName());
    if (route == null) {
      throw new IllegalArgumentException("No outbound route for %s".formatted(type.getName()));
    }
    return route;
  }

  public String inputFor(String listener) {
    var topic = inbound.get(listener);
    if (topic == null) {
      throw new IllegalArgumentException("No inbound topic for listener %s".formatted(listener));
    }
    return topic;
  }

  public enum Channel {
    KAFKA
  }

  public record Route(Channel channel, String destination) {

    public Route {
      Objects.requireNonNull(channel, "channel");
      Objects.requireNonNull(destination, "destination");
    }
  }
}

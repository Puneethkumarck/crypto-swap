package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class EventRoutingTest {

  private static final EventRouting ROUTING = new Binder(new MapConfigurationPropertySource(Map.of(
    "application.event-routing.inbound.deposit-notification", "deposits",
    "application.event-routing.outbound.ExchangeStatusChangedEvent.channel", "KAFKA",
    "application.event-routing.outbound.ExchangeStatusChangedEvent.destination", "status")))
    .bindOrCreate("application.event-routing", EventRouting.class);

  @Test
  void shouldRouteAContractToItsTopicByItsSimpleName() {
    // when
    var actual = ROUTING.outputFor(ExchangeStatusChangedEvent.class);

    // then
    assertThat(actual).isEqualTo(new EventRouting.Route(EventRouting.Channel.KAFKA, "status"));
  }

  @Test
  void shouldRefuseAContractWithoutARoute() {
    // when / then
    assertThatThrownBy(() -> ROUTING.outputFor(ExchangeResponse.class))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbound route for " + ExchangeResponse.class.getName());
  }

  @Test
  void shouldKeepTheConsumedTopics() {
    // when
    var actual = ROUTING.inbound();

    // then
    assertThat(actual).isEqualTo(Map.of("deposit-notification", "deposits"));
  }
}

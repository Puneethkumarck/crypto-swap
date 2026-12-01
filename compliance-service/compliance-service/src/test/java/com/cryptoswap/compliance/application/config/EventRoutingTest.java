package com.cryptoswap.compliance.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class EventRoutingTest {

  private static final EventRouting ROUTING = new Binder(new MapConfigurationPropertySource(Map.of(
    "application.event-routing.inbound.deposit-screening-request", "requests",
    "application.event-routing.outbound.DepositScreeningDecision.channel", "KAFKA",
    "application.event-routing.outbound.DepositScreeningDecision.destination", "results")))
    .bindOrCreate("application.event-routing", EventRouting.class);

  @Test
  void shouldRouteAContractToItsTopicByItsSimpleName() {
    // when
    var actual = ROUTING.outputFor(DepositScreeningDecision.class);

    // then
    assertThat(actual).isEqualTo(new EventRouting.Route(EventRouting.Channel.KAFKA, "results"));
  }

  @Test
  void shouldRefuseAContractWithoutARoute() {
    // when / then
    assertThatThrownBy(() -> ROUTING.outputFor(DepositScreeningRequest.class))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbound route for " + DepositScreeningRequest.class.getName());
  }

  @Test
  void shouldNameTheTopicOfAListener() {
    // when
    var actual = ROUTING.inputFor("deposit-screening-request");

    // then
    assertThat(actual).isEqualTo("requests");
  }

  @Test
  void shouldRefuseAListenerWithoutATopic() {
    // when / then
    assertThatThrownBy(() -> ROUTING.inputFor("unknown"))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No inbound topic for listener unknown");
  }

  @Test
  void shouldDeclareThreePartitionsByDefault() {
    // when
    var actual = ROUTING.partitions();

    // then
    assertThat(actual).isEqualTo(3);
  }
}

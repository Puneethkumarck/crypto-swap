package com.cryptoswap.custody.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.event.DepositNotification;
import com.cryptoswap.custody.application.config.EventRouting.Channel;
import com.cryptoswap.custody.application.config.EventRouting.Route;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventRoutingTest {

  private final EventRouting routing = new EventRouting(
    Map.of("DepositNotification", new Route(Channel.KAFKA, "test-cswap-custody.deposit-notifications.v1")));

  @Test
  void shouldRouteAContractByItsSimpleName() {
    // when
    var actual = routing.outputFor(DepositNotification.class);

    // then
    assertThat(actual).isEqualTo(new Route(Channel.KAFKA, "test-cswap-custody.deposit-notifications.v1"));
  }

  @Test
  void shouldRefuseATypeWithoutARoute() {
    // when / then
    assertThatThrownBy(() -> routing.outputFor(Integer.class))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbound route for Integer");
  }
}

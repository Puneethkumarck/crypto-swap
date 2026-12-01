package com.cryptoswap.venue.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import com.cryptoswap.venue.api.model.WatchDepositCommand;
import com.cryptoswap.venue.application.config.EventRouting.Channel;
import com.cryptoswap.venue.application.config.EventRouting.Route;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventRoutingTest {

  private static final Route RESULTS = new Route(Channel.KAFKA, "test-venue-deposit-watch-status-notifications");

  @Test
  void shouldRouteAContractByItsSimpleName() {
    // given
    var routing = new EventRouting(Map.of("DepositCreditedEvent", RESULTS));

    // when
    var actual = routing.outputFor(DepositCreditedEvent.class);

    // then
    assertThat(actual).isEqualTo(RESULTS);
  }

  @Test
  void shouldRefuseAContractWithNoRoute() {
    // given
    var routing = new EventRouting(Map.of("DepositCreditedEvent", RESULTS));

    // when / then
    assertThatThrownBy(() -> routing.outputFor(WatchDepositCommand.class))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbound route for WatchDepositCommand");
  }

  @Test
  void shouldHaveNoRoutesWhenNoneAreConfigured() {
    // when
    var routing = new EventRouting(null);

    // then
    assertThat(routing.outbound()).isEmpty();
  }
}

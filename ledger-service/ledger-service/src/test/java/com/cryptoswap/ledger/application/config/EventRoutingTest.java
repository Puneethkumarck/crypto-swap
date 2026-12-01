package com.cryptoswap.ledger.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventRoutingTest {

  private static final EventRouting.Route RESULTS = new EventRouting.Route(EventRouting.Channel.KAFKA, "results");
  private static final EventRouting ROUTING = new EventRouting(Map.of("PostingRequestedEvent", "requests"),
    Map.of("PostingProcessedEvent", RESULTS));

  @Test
  void shouldRouteAContractByItsSimpleName() {
    // when
    var actual = ROUTING.outputFor(PostingProcessedEvent.class);

    // then
    assertThat(actual).isEqualTo(RESULTS);
  }

  @Test
  void shouldRefuseAContractWithNoRoute() {
    // when / then
    assertThatThrownBy(() -> ROUTING.outputFor(PostingRequestedEvent.class))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbound route for " + PostingRequestedEvent.class.getName());
  }
}

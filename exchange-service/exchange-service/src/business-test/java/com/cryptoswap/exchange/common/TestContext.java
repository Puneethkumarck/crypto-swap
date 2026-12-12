package com.cryptoswap.exchange.common;

import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.WatchDepositCommand;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import lombok.Builder;
import java.util.Objects;
import org.springframework.core.env.Environment;

@Builder(toBuilder = true)
public record TestContext(
  String kafkaBrokers,
  String postingRequests,
  String postingResults,
  String screeningRequests,
  String screeningResults,
  String addressScreeningRequests,
  String addressScreeningResults,
  String transferRequests,
  String transferResults,
  String watchRequests,
  String venueCredits,
  String orderRequests,
  String orderResults,
  String withdrawRequests,
  String withdrawResults) {

  public static TestContext of(Environment environment, EventRouting routing) {
    return TestContext.builder()
      .kafkaBrokers(Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS)))
      .postingRequests(routing.outputFor(PostingRequestedEvent.class).destination())
      .postingResults(routing.inbound().get("posting-result"))
      .screeningRequests(routing.outputFor(DepositScreeningRequest.class).destination())
      .screeningResults(routing.inbound().get("deposit-screening-result"))
      .addressScreeningRequests(routing.outputFor(AddressScreeningRequest.class).destination())
      .addressScreeningResults(routing.inbound().get("address-screening-result"))
      .transferRequests(routing.outputFor(RequestTransferCommand.class).destination())
      .transferResults(routing.inbound().get("transfer-result"))
      .watchRequests(routing.outputFor(WatchDepositCommand.class).destination())
      .venueCredits(routing.inbound().get("venue-credit"))
      .orderRequests(routing.outputFor(PlaceVenueOrderCommand.class).destination())
      .orderResults(routing.inbound().get("venue-order-result"))
      .withdrawRequests(routing.outputFor(WithdrawCommand.class).destination())
      .withdrawResults(routing.inbound().get("withdrawal-result"))
      .build();
  }
}

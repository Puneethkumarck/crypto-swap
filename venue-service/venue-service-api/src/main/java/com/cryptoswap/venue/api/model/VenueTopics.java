package com.cryptoswap.venue.api.model;

// venue-service's Kafka topics (ADR-0014). Each service puts its application.resource-name-prefix in
// front of the name, so environments that share a broker do not share topics.
public final class VenueTopics {

  // WatchDepositCommand, owned by venue-service, which consumes it.
  public static final String WATCH_DEPOSIT_COMMANDS = "venue-watch-deposit-commands";
  // Where a WatchDepositCommand that cannot be processed ends up; a record here raises an alert.
  public static final String WATCH_DEPOSIT_COMMANDS_DLQ = WATCH_DEPOSIT_COMMANDS + "-dlq";
  // DepositCreditedEvent, published by venue-service.
  public static final String DEPOSIT_WATCH_STATUS_NOTIFICATIONS = "venue-deposit-watch-status-notifications";

  // PlaceVenueOrderCommand, owned by venue-service, which consumes it.
  public static final String PLACE_ORDER_COMMANDS = "venue-place-order-commands";
  // Where a PlaceVenueOrderCommand that cannot be processed ends up; a record here raises an alert.
  public static final String PLACE_ORDER_COMMANDS_DLQ = PLACE_ORDER_COMMANDS + "-dlq";
  // VenueOrderSettledEvent, published by venue-service.
  public static final String VENUE_ORDER_STATUS_NOTIFICATIONS = "venue-venue-order-status-notifications";

  // WithdrawCommand, owned by venue-service, which consumes it.
  public static final String WITHDRAW_COMMANDS = "venue-withdraw-commands";
  // Where a WithdrawCommand that cannot be processed ends up; a record here raises an alert.
  public static final String WITHDRAW_COMMANDS_DLQ = WITHDRAW_COMMANDS + "-dlq";
  // WithdrawalSettledEvent, published by venue-service.
  public static final String WITHDRAWAL_STATUS_NOTIFICATIONS = "venue-withdrawal-status-notifications";

  private VenueTopics() {
  }
}

package com.cryptoswap.venue.api.model;

public final class VenueTopics {

  public static final String WATCH_DEPOSIT_COMMANDS = "venue-watch-deposit-commands";
  public static final String WATCH_DEPOSIT_COMMANDS_DLQ = WATCH_DEPOSIT_COMMANDS + "-dlq";
  public static final String DEPOSIT_WATCH_STATUS_NOTIFICATIONS = "venue-deposit-watch-status-notifications";

  public static final String PLACE_ORDER_COMMANDS = "venue-place-order-commands";
  public static final String PLACE_ORDER_COMMANDS_DLQ = PLACE_ORDER_COMMANDS + "-dlq";
  public static final String VENUE_ORDER_STATUS_NOTIFICATIONS = "venue-venue-order-status-notifications";

  public static final String WITHDRAW_COMMANDS = "venue-withdraw-commands";
  public static final String WITHDRAW_COMMANDS_DLQ = WITHDRAW_COMMANDS + "-dlq";
  public static final String WITHDRAWAL_STATUS_NOTIFICATIONS = "venue-withdrawal-status-notifications";

  private VenueTopics() {
  }
}

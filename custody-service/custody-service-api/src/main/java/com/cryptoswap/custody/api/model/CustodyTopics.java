package com.cryptoswap.custody.api.model;

public final class CustodyTopics {

  public static final String TRANSFER_REQUESTS = "custody.transfer-requests.v1";
  public static final String TRANSFER_RESULTS = "custody.transfer-results.v1";
  public static final String DEPOSIT_ADDRESS_RELEASES = "custody.deposit-address-releases.v1";
  public static final String DEPOSIT_NOTIFICATIONS = "custody.deposit-notifications.v1";
  public static final String DEPOSIT_DROPPED_NOTIFICATIONS = "custody.deposit-dropped-notifications.v1";
  public static final String DEAD_LETTER_SUFFIX = "-dlq";

  private CustodyTopics() {
  }
}

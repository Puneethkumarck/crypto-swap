package com.cryptoswap.custody.api.model;

// custody-service's Kafka topics (ADR-0014); each name carries its contract's version. A topic a
// service consumes has a dead-letter topic named with DEAD_LETTER_SUFFIX, where a record raises an
// alert.
public final class CustodyTopics {

  // RequestTransferCommand, owned by custody-service, which consumes it.
  public static final String TRANSFER_REQUESTS = "custody.transfer-requests.v1";
  // TransferSettledEvent, published by custody-service.
  public static final String TRANSFER_RESULTS = "custody.transfer-results.v1";
  // ReleaseDepositAddressCommand, owned by custody-service, which consumes it.
  public static final String DEPOSIT_ADDRESS_RELEASES = "custody.deposit-address-releases.v1";
  // DepositNotification, published by custody-service.
  public static final String DEPOSIT_NOTIFICATIONS = "custody.deposit-notifications.v1";
  // DepositDroppedNotification, published by custody-service.
  public static final String DEPOSIT_DROPPED_NOTIFICATIONS = "custody.deposit-dropped-notifications.v1";
  public static final String DEAD_LETTER_SUFFIX = "-dlq";

  private CustodyTopics() {
  }
}

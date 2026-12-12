package com.cryptoswap.exchange.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  private static final String PREFIX = "CSW-EXC-";
  private static final int MAX = 9999;

  public static final String INVALID_REQUEST = code(1);
  public static final String NOT_ADMITTED = code(2);
  public static final String ROUTE_NOT_FOUND = code(3);
  public static final String METHOD_NOT_ALLOWED = code(4);
  public static final String REQUEST_NOT_SERVED = code(5);
  public static final String UNKNOWN_ASSET = code(6);
  public static final String UNSUPPORTED_PAIR = code(7);
  public static final String INVALID_AMOUNT = code(8);
  public static final String TOO_MANY_DECIMALS = code(9);
  public static final String BELOW_MINIMUM = code(10);
  public static final String ABOVE_MAXIMUM = code(11);
  public static final String VENUE_UNAVAILABLE = code(12);
  public static final String NOT_ACCEPTABLE = code(13);
  public static final String INVALID_RECIPIENT_ADDRESS = code(15);
  public static final String INVALID_REFUND_ADDRESS = code(16);
  public static final String RECIPIENT_ADDRESS_REFUSED = code(17);
  public static final String IDEMPOTENCY_KEY_REUSED = code(18);
  public static final String EXCHANGE_NOT_FOUND = code(19);
  public static final String SERVICE_UNAVAILABLE = code(20);
  public static final String CREATION_PAUSED = code(21);
  public static final String CONCURRENT_CHANGE = code(22);
  public static final String UNASSIGNED_DEPOSIT_NOT_FOUND = code(23);
  public static final String DEPOSIT_NOT_RETURNABLE = code(24);
  public static final String DEPOSIT_BELOW_NETWORK_FEE = code(25);
  public static final String INVALID_RETURN_ADDRESS = code(26);
  public static final String CREATION_RATE_LIMITED = code(27);
  public static final String TOO_MANY_OPEN_EXCHANGES = code(28);
  public static final String DEPOSIT_ADDRESS_POOL_EMPTY = code(29);
  public static final String ACTION_SECRET_REFUSED = code(30);
  public static final String REFUND_ADDRESS_NOT_WANTED = code(31);
  public static final String APPROVAL_NOT_WANTED = code(32);
  public static final String REFUND_ADDRESS_NOT_SETTABLE = code(33);
  public static final String ACTION_LINK_NOT_WANTED = code(34);
  public static final String EMAIL_UNAVAILABLE = code(35);
  public static final String REVIEW_NOT_OPEN = code(36);
  public static final String RECOVERY_NOT_OFFERED = code(37);
  public static final String POSTING_RETRY_NOT_OFFERED = code(38);
  public static final String HELD_REFUND_ADDRESS_NOT_OPEN = code(39);
  public static final String EXTRA_DEPOSIT_NOT_ACTIONABLE = code(40);
  public static final String EXTRA_DEPOSIT_RETRY_NOT_OFFERED = code(41);
  public static final String EXTRA_DEPOSIT_NOT_FOUND = code(42);
  public static final String COOLDOWN_REVIEW_NOT_OPEN = code(43);
  public static final String RESCREEN_NOT_OFFERED = code(44);
  public static final String REPORT_NOT_DUE = code(45);
  public static final String WRITE_OFF_NOT_FOUND = code(46);
  public static final String WRITE_OFF_ACTION_NOT_OFFERED = code(47);
  public static final String REFUND_ADDRESS_REFUSED = code(48);
  public static final String RETURN_DESTINATION_REFUSED = code(49);
  public static final String INTERNAL_ERROR = code(500);

  static String code(int number) {
    if (number < 0 || number > MAX) {
      throw new IllegalArgumentException("An error code number is 0 to %d, got %d".formatted(MAX, number));
    }
    return PREFIX + "%04d".formatted(number);
  }
}

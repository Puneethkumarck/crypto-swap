package com.cryptoswap.exchange.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// Every error code exchange-service answers with, CSW-EXC-NNNN (ADR-0010); each names one kind of
// failure and is never reused.
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  private static final String PREFIX = "CSW-EXC-";
  private static final int MAX = 9999;

  // A parameter is missing or malformed.
  public static final String INVALID_REQUEST = code(1);
  // The path is outside the admitted routes, or an ops route was called without an operator's key
  // (ADR-0012, ADR-0017, ADR-0025).
  public static final String NOT_ADMITTED = code(2);
  // No route under the admitted paths matches.
  public static final String ROUTE_NOT_FOUND = code(3);
  // The route exists but not for this HTTP method.
  public static final String METHOD_NOT_ALLOWED = code(4);
  // Any other request Spring MVC refuses with a 4xx status.
  public static final String REQUEST_NOT_SERVED = code(5);
  // An Asset outside BTC, ETH, USDT and USDC.
  public static final String UNKNOWN_ASSET = code(6);
  // The same Asset on both sides of a pair.
  public static final String UNSUPPORTED_PAIR = code(7);
  // The amount is not a positive plain decimal.
  public static final String INVALID_AMOUNT = code(8);
  // The amount has more decimal places than its Asset allows.
  public static final String TOO_MANY_DECIMALS = code(9);
  // The amount to send is below the pair's minimum.
  public static final String BELOW_MINIMUM = code(10);
  // The amount to send is above the pair's maximum.
  public static final String ABOVE_MAXIMUM = code(11);
  // The Venue gave no usable terms now; the caller may retry later (ADR-0019).
  public static final String VENUE_UNAVAILABLE = code(12);
  // The caller accepts no representation the route can write; the error itself is still JSON.
  public static final String NOT_ACCEPTABLE = code(13);
  // 14 is retired: it was venue-service's 4xx answered 400. ADR-0019 makes that a sanitised 500
  // (INTERNAL_ERROR), and the number is never given to another kind of failure.
  // custody-service judged the Recipient Address not valid for the receive Asset.
  public static final String INVALID_RECIPIENT_ADDRESS = code(15);
  // custody-service judged the Refund Address not valid for the send Asset.
  public static final String INVALID_REFUND_ADDRESS = code(16);
  // compliance-service's screening did not let the Recipient Address proceed.
  public static final String RECIPIENT_ADDRESS_REFUSED = code(17);
  // The Idempotency-Key was already used for a creation, or a Refund Address (#31), with a different payload.
  public static final String IDEMPOTENCY_KEY_REUSED = code(18);
  // No Exchange has the Exchange ID.
  public static final String EXCHANGE_NOT_FOUND = code(19);
  // A crypto-swap service the request needs is unavailable, or creation ran past its budget; the caller may
  // retry, a Guest's creation with the same Idempotency-Key (ADR-0019, #80; the Ops Console's reads, #36).
  public static final String SERVICE_UNAVAILABLE = code(20);
  // An operator paused the creation of new Exchanges for the pair or for all pairs (#35).
  public static final String CREATION_PAUSED = code(21);
  // Another operator changed the same record at the same moment; the change may be sent again (#35).
  public static final String CONCURRENT_CHANGE = code(22);
  // No unassigned deposit has the ID (#44).
  public static final String UNASSIGNED_DEPOSIT_NOT_FOUND = code(23);
  // The unassigned deposit cannot be returned now: its Posting is not recorded, it was dropped, or a return is in
  // flight or done (#44).
  public static final String DEPOSIT_NOT_RETURNABLE = code(24);
  // The unassigned deposit is no larger than the network fee its return would cost (#44).
  public static final String DEPOSIT_BELOW_NETWORK_FEE = code(25);
  // custody-service judged the address an unassigned deposit is returned to not valid for its Asset (#44).
  public static final String INVALID_RETURN_ADDRESS = code(26);
  // Too many creation attempts came from the Guest's address within the rate limit's window (#46, ADR-0027).
  public static final String CREATION_RATE_LIMITED = code(27);
  // As many Exchanges as the cap allows, created from the Guest's address, wait for a deposit (#46, ADR-0027).
  public static final String TOO_MANY_OPEN_EXCHANGES = code(28);
  // custody-service has no Deposit Address free for the send Asset; the Guest may try again later (#46).
  public static final String DEPOSIT_ADDRESS_POOL_EMPTY = code(29);
  // The action secret sent with a Guest's action is not the Exchange's (ADR-0009, #31).
  public static final String ACTION_SECRET_REFUSED = code(30);
  // A Refund Address was given to an Exchange that wants none: no refund is due, or one is on file (#31).
  public static final String REFUND_ADDRESS_NOT_WANTED = code(31);
  // An answer to a new Estimate was given to an Exchange that waits for none: it is not in Awaiting Approval, an answer
  // is on file, or the deadline for it has passed (#32).
  public static final String APPROVAL_NOT_WANTED = code(32);
  // An operator's Refund Address came once the refund is requested or being requested, or for an Exchange with nothing
  // to refund (#42).
  public static final String REFUND_ADDRESS_NOT_SETTABLE = code(33);
  // An operator asked to reissue the action link of an Exchange that waits for no answer from the Guest (#43).
  public static final String ACTION_LINK_NOT_WANTED = code(34);
  // The email vendor could not be reached for an operator's reissued link; the same Idempotency-Key sends again (#43).
  public static final String EMAIL_UNAVAILABLE = code(35);
  public static final String INTERNAL_ERROR = code(500);

  static String code(int number) {
    if (number < 0 || number > MAX) {
      throw new IllegalArgumentException("An error code number is 0 to %d, got %d".formatted(MAX, number));
    }
    return PREFIX + "%04d".formatted(number);
  }
}

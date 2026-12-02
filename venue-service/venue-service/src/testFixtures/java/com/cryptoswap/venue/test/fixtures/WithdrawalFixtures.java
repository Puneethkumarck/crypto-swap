package com.cryptoswap.venue.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalOrder;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class WithdrawalFixtures {

  public static final Instant REQUESTED_AT = Instant.parse("2026-12-01T10:00:00Z");
  public static final Clock REQUEST_CLOCK = Clock.fixed(REQUESTED_AT, ZoneOffset.UTC);
  public static final Duration CLAIM = Duration.ofSeconds(30);
  // A moment after a claim taken at REQUESTED_AT has ended.
  public static final Clock CLAIM_ENDED_CLOCK = Clock.fixed(REQUESTED_AT.plus(CLAIM).plusSeconds(1), ZoneOffset.UTC);
  // A moment past the resend horizon of a first send at REQUESTED_AT.
  public static final Clock TOO_LATE_CLOCK = Clock.fixed(REQUESTED_AT.plus(Withdrawal.RESEND_HORIZON),
    ZoneOffset.UTC);
  public static final Instant SETTLED_AT = Instant.parse("2026-12-01T10:30:00Z");
  public static final Clock SETTLE_CLOCK = Clock.fixed(SETTLED_AT, ZoneOffset.UTC);
  public static final UUID EXCHANGE_ID = UUID.fromString("5d2c9a51-3c0e-4f6b-9a7e-1f8b2c3d4e5f");
  public static final String REFERENCE = "withdrawal-" + EXCHANGE_ID;
  public static final String RECIPIENT_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";
  public static final String VENUE_WITHDRAWAL_REFERENCE = "7213fea8e94b4a5593d507237e5a555b";
  public static final String TRANSACTION_HASH = "0xb5ef8c13b968a406cc62a93a8bd80f9e9a906ef1b3fcf20a2e48573c17659268";
  public static final BigDecimal FEE = new BigDecimal("0.00123");
  public static final String SOME_REFUSAL = "Binance refused the withdrawal with 400 and code -4026";
  public static final String SOME_FAILURE = "Binance reported the withdrawal rejected (status 3)";

  @Builder(builderMethodName = "requestWithdrawalBuilder", builderClassName = "RequestWithdrawalBuilder")
  private static RequestWithdrawal requestWithdrawal(UUID exchangeId, String idempotencyReference,
    CryptoAmount amount, String address) {
    return new RequestWithdrawal(exchangeId, idempotencyReference, amount, address);
  }

  // Withdraws 0.5 ETH to RECIPIENT_ADDRESS.
  public static RequestWithdrawalBuilder aRequestWithdrawal() {
    return requestWithdrawalBuilder().exchangeId(EXCHANGE_ID).idempotencyReference(REFERENCE)
      .amount(new CryptoAmount(new BigDecimal("0.5"), Asset.ETH)).address(RECIPIENT_ADDRESS);
  }

  public static final RequestWithdrawal WITHDRAW_ETH = aRequestWithdrawal().build();

  // A withdrawal order under a new withdrawOrderId.
  public static WithdrawalOrder withdrawalOrder(Asset asset, String amount) {
    return new WithdrawalOrder(UUID.randomUUID().toString(), new CryptoAmount(new BigDecimal(amount), asset),
      RECIPIENT_ADDRESS);
  }

  // A withdrawal recorded and claimed at REQUESTED_AT.
  public static Withdrawal newWithdrawal(RequestWithdrawal request) {
    return Withdrawal.createNew(request, REQUEST_CLOCK, CLAIM);
  }

  public static Withdrawal newWithdrawal() {
    return newWithdrawal(WITHDRAW_ETH);
  }

  // A withdrawal whose send an earlier delivery attempted at REQUESTED_AT.
  public static Withdrawal attemptedWithdrawal() {
    return newWithdrawal().recordSendAttempt(REQUEST_CLOCK, CLAIM).withdrawal();
  }

  // A withdrawal the Venue accepted, awaiting its confirmation.
  public static Withdrawal acceptedWithdrawal() {
    return attemptedWithdrawal().accept(VENUE_WITHDRAWAL_REFERENCE, REQUEST_CLOCK).withdrawal();
  }

  public static Withdrawal completedWithdrawal() {
    return acceptedWithdrawal().complete(TRANSACTION_HASH, FEE, SETTLE_CLOCK).withdrawal();
  }

  public static Withdrawal refusedWithdrawal() {
    return attemptedWithdrawal().failSend(SOME_REFUSAL, SETTLE_CLOCK).withdrawal();
  }
}

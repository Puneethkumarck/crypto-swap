package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.api.model.GuestExchangeFixtures;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.Channel;
import com.cryptoswap.exchange.domain.exchange.model.core.CreateExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.LateDepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

// One Guest's Exchange of 0.5 BTC for ETH on the guest-estimate spec's worked example, created at
// SOME_CREATION_TIME with a 24-hour deposit window. Exchanges are made through Exchange.createNew, as
// a Guest's creation makes them.
@NoArgsConstructor(access = PRIVATE)
public final class ExchangeFixtures {

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  // The values a Guest sends, the same as exchange-service-api's fixtures.
  public static final IdempotencyKey SOME_IDEMPOTENCY_KEY = IdempotencyKey.parse(
    GuestExchangeFixtures.SOME_IDEMPOTENCY_KEY);
  public static final IdempotencyKey SOME_REFUND_ADDRESS_KEY = IdempotencyKey.parse(
    GuestExchangeFixtures.SOME_REFUND_ADDRESS_KEY);
  // Another key and another Bitcoin address, for a second request of a Refund Address (#31).
  public static final IdempotencyKey OTHER_REFUND_ADDRESS_KEY = IdempotencyKey.parse(
    "6b1e0c2d-7a3f-4e9b-a5c4-1d2e3f4a5b6c");
  public static final String OTHER_REFUND_ADDRESS = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4";
  public static final String SOME_ACTION_SECRET = GuestExchangeFixtures.SOME_ACTION_SECRET;
  public static final ActionSecretHash SOME_ACTION_SECRET_HASH = ActionSecretHash.of(SOME_ACTION_SECRET);
  public static final String SOME_RECIPIENT_ADDRESS = GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
  public static final String SOME_REFUND_ADDRESS = GuestExchangeFixtures.SOME_REFUND_ADDRESS;
  public static final String SOME_EMAIL = GuestExchangeFixtures.SOME_EMAIL;
  public static final String SOME_DEPOSIT_ADDRESS = GuestExchangeFixtures.SOME_DEPOSIT_ADDRESS;

  public static final Instant SOME_CREATION_TIME = Instant.parse("2026-12-02T10:15:30.123456Z");
  public static final Clock SOME_CLOCK = Clock.fixed(SOME_CREATION_TIME, ZoneOffset.UTC);
  public static final DepositWindow SOME_DEPOSIT_WINDOW = new DepositWindow(Duration.ofHours(24));
  public static final Instant SOME_DEPOSIT_DEADLINE = SOME_CREATION_TIME.plus(Duration.ofHours(24));
  // The expiry runs a minute after the deadline; the late-deposit window is the 7 days the service ships with.
  public static final Instant SOME_EXPIRY_TIME = SOME_DEPOSIT_DEADLINE.plus(Duration.ofMinutes(1));
  public static final Clock SOME_EXPIRY_CLOCK = Clock.fixed(SOME_EXPIRY_TIME, ZoneOffset.UTC);
  public static final LateDepositWindow SOME_LATE_DEPOSIT_WINDOW = new LateDepositWindow(Duration.ofDays(7));
  public static final Instant SOME_LATE_DEPOSIT_DEADLINE = SOME_DEPOSIT_DEADLINE.plus(Duration.ofDays(7));

  // 0.5 BTC sent for ETH, with a Refund Address and an email.
  public static final CreateExchange CREATE_EXCHANGE = createExchangeBuilder().build();

  public static final CreationRequest SOME_CREATION_REQUEST = new CreationRequest(Channel.WEB, SOME_IDEMPOTENCY_KEY,
    CREATE_EXCHANGE.payloadHash(), SOME_EXCHANGE_ID);

  public static final NewExchange NEW_EXCHANGE = new NewExchange(SOME_EXCHANGE_ID, CREATE_EXCHANGE,
    BTC_ETH_SEND_ESTIMATE, SOME_DEPOSIT_ADDRESS, SOME_IP_KEY);

  public static CreateExchange.CreateExchangeBuilder createExchangeBuilder() {
    return CreateExchange.builder()
      .channel(Channel.WEB)
      .idempotencyKey(SOME_IDEMPOTENCY_KEY)
      .pair(BTC_ETH)
      .entered(new EnteredAmount(Side.SEND, cryptoAmount("0.5", Asset.BTC)))
      .recipientAddress(SOME_RECIPIENT_ADDRESS)
      .refundAddress(SOME_REFUND_ADDRESS)
      .email(SOME_EMAIL)
      .actionSecretHash(SOME_ACTION_SECRET_HASH);
  }

  // The Exchange CREATE_EXCHANGE records, in Waiting.
  public static Exchange createdExchange() {
    return Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
  }

  // The Exchange CREATE_EXCHANGE records, created with no email (it is optional, #3), in Waiting.
  public static Exchange createdExchangeWithoutEmail() {
    var request = createExchangeBuilder().email(null).build();
    return Exchange.createNew(new NewExchange(SOME_EXCHANGE_ID, request, BTC_ETH_SEND_ESTIMATE, SOME_DEPOSIT_ADDRESS,
      SOME_IP_KEY), SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
  }

  // The Exchange CREATE_EXCHANGE records, Expired at SOME_EXPIRY_TIME with no deposit.
  public static Exchange expiredExchange() {
    return createdExchange().expire(SOME_EXPIRY_CLOCK).exchange();
  }

  // The same Exchange under another Exchange ID.
  public static Exchange createdExchange(UUID exchangeId) {
    return createdExchange(exchangeId, SOME_IDEMPOTENCY_KEY);
  }

  // CREATE_EXCHANGE as a new Exchange under its own Exchange ID and key, so tests sharing a database do not
  // meet.
  public static NewExchange uniqueNewExchange() {
    var request = createExchangeBuilder().idempotencyKey(new IdempotencyKey(UUID.randomUUID())).build();
    return new NewExchange(Exchange.newExchangeId(), request, BTC_ETH_SEND_ESTIMATE, SOME_DEPOSIT_ADDRESS, SOME_IP_KEY);
  }

  // CREATE_EXCHANGE as a new Exchange under its own Exchange ID and key, created from the address of the IP key.
  public static Exchange uniqueExchangeCreatedFrom(IpKey ipKey) {
    var request = createExchangeBuilder().idempotencyKey(new IdempotencyKey(UUID.randomUUID())).build();
    return Exchange.createNew(new NewExchange(Exchange.newExchangeId(), request, BTC_ETH_SEND_ESTIMATE,
      SOME_DEPOSIT_ADDRESS, ipKey), SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
  }

  // As uniqueNewExchange, with no Refund Address, so a refund due leaves it in Refund Pending (#31).
  public static NewExchange uniqueNewExchangeWithoutRefundAddress() {
    var request = createExchangeBuilder().idempotencyKey(new IdempotencyKey(UUID.randomUUID())).refundAddress(null)
      .build();
    return new NewExchange(Exchange.newExchangeId(), request, BTC_ETH_SEND_ESTIMATE, SOME_DEPOSIT_ADDRESS,
      SOME_IP_KEY);
  }

  // The same Exchange under another Exchange ID and idempotency key.
  public static Exchange createdExchange(UUID exchangeId, IdempotencyKey key) {
    var request = createExchangeBuilder().idempotencyKey(key).build();
    return Exchange
      .createNew(new NewExchange(exchangeId, request, BTC_ETH_SEND_ESTIMATE, SOME_DEPOSIT_ADDRESS, SOME_IP_KEY),
        SOME_DEPOSIT_WINDOW, SOME_CLOCK)
      .exchange();
  }
}

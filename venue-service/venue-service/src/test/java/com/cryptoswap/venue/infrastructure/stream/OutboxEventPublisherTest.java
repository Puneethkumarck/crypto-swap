package com.cryptoswap.venue.infrastructure.stream;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import com.cryptoswap.venue.api.model.VenueOrderOutcome;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import com.cryptoswap.venue.api.model.WithdrawalOutcome;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.venueorder.model.events.VenueOrderSettled;
import com.cryptoswap.venue.domain.withdrawal.model.events.WithdrawalSettled;
import com.cryptoswap.venue.infrastructure.stream.mapper.DepositEventMapperImpl;
import com.cryptoswap.venue.infrastructure.stream.mapper.VenueOrderEventMapperImpl;
import com.cryptoswap.venue.infrastructure.stream.mapper.WithdrawalEventMapperImpl;
import com.cryptoswap.venue.test.fixtures.VenueOrderFixtures;
import com.cryptoswap.venue.test.fixtures.WithdrawalFixtures;
import io.namastack.outbox.Outbox;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxEventPublisherTest {

  private static final Instant SEEN_AT = Instant.parse("2026-12-01T08:00:00Z");

  @Mock
  private Outbox outbox;

  private OutboxEventPublisher publisher;

  @BeforeEach
  void setUp() {
    publisher = new OutboxEventPublisher(outbox, new DepositEventMapperImpl(), new VenueOrderEventMapperImpl(),
      new WithdrawalEventMapperImpl());
  }

  @Test
  void shouldScheduleTheWithdrawalResultKeyedByTheExchangeId() {
    // given
    var withdrawal = WithdrawalFixtures.acceptedWithdrawal();
    var event = (WithdrawalSettled) withdrawal.complete(WithdrawalFixtures.TRANSACTION_HASH, WithdrawalFixtures.FEE,
      WithdrawalFixtures.SETTLE_CLOCK).event();

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(new WithdrawalSettledEvent(withdrawal.publicId(), withdrawal.exchangeId(),
      withdrawal.idempotencyReference(), new CryptoAmountResponse("0.5", Asset.ETH),
      WithdrawalFixtures.RECIPIENT_ADDRESS, WithdrawalOutcome.COMPLETED, WithdrawalFixtures.VENUE_WITHDRAWAL_REFERENCE,
      WithdrawalFixtures.TRANSACTION_HASH, new CryptoAmountResponse("0.00123", Asset.ETH), null,
      WithdrawalFixtures.SETTLED_AT), withdrawal.exchangeId().toString());
  }

  @Test
  void shouldScheduleTheCreditKeyedByTheExchangeId() {
    // given
    var watch = openWatch();
    var event = (DepositCredited) watch.credit(new BigDecimal("2.50"), Clock.fixed(SEEN_AT, ZoneOffset.UTC)).event();

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(new DepositCreditedEvent(watch.publicId(), watch.exchangeId(),
      watch.idempotencyReference(), Asset.USDT, watch.transactionHash(),
      new CryptoAmountResponse("2.5", Asset.USDT), SEEN_AT),
      watch.exchangeId().toString());
  }

  @Test
  void shouldScheduleTheVenueOrderResultKeyedByTheExchangeId() {
    // given
    var order = VenueOrderFixtures.newOrder();
    var event = (VenueOrderSettled) order.complete(VenueOrderFixtures.SOME_FILL, VenueOrderFixtures.SETTLE_CLOCK)
      .event();

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(new VenueOrderSettledEvent(order.publicId(), order.exchangeId(),
      order.idempotencyReference(), Asset.ETH, Asset.USDT, new CryptoAmountResponse("0.5", Asset.ETH),
      VenueOrderOutcome.COMPLETED, VenueOrderFixtures.VENUE_ORDER_REFERENCE,
      new CryptoAmountResponse("0.5", Asset.ETH), new CryptoAmountResponse("0", Asset.ETH),
      new CryptoAmountResponse("1500.25", Asset.USDT), new CryptoAmountResponse("1.500125", Asset.USDT), "3000.5",
      null, VenueOrderFixtures.SETTLED_AT, new CryptoAmountResponse("0", Asset.ETH)), order.exchangeId().toString());
  }

  @Test
  void shouldScheduleNothingForATransitionWithNoEvent() {
    // when
    publisher.publish(null);

    // then
    then(outbox).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnEventWithNoContract() {
    // given
    StateChangedEvent unknown = UUID::randomUUID;

    // when / then
    assertThatThrownBy(() -> publisher.publish(unknown))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessageStartingWith("No contract for ");
    then(outbox).shouldHaveNoInteractions();
  }
}

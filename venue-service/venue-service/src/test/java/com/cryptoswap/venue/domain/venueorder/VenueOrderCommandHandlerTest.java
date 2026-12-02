package com.cryptoswap.venue.domain.venueorder;

import static com.cryptoswap.venue.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.CLAIM;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SELL_ETH_FOR_USDT;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SOME_FILL;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SOME_REJECTION;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.aPlaceVenueOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.attemptedOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.completedOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.newOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.IdempotencyException;
import com.cryptoswap.venue.domain.exceptions.VenueOrderNotFoundException;
import com.cryptoswap.venue.domain.exceptions.VenueOrderRaceException;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrderClaim;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VenueOrderCommandHandlerTest {

  @Mock
  private VenueOrderRepository repository;

  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private VenueOrderCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new VenueOrderCommandHandler(repository, publisher, new VenueOrderClaim(CLAIM), CLAIM_ENDED_CLOCK);
  }

  @Nested
  class WhenRecording {

    @Test
    void shouldRecordAndClaimANewRequest() {
      // given
      var expected = VenueOrder.createNew(SELL_ETH_FOR_USDT, CLAIM_ENDED_CLOCK, CLAIM);
      given(repository.findByReference(SELL_ETH_FOR_USDT.idempotencyReference())).willReturn(Optional.empty());
      given(repository.save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"))).willReturn(expected);

      // when
      handler.record(SELL_ETH_FOR_USDT);

      // then
      then(repository).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"));
    }

    @Test
    void shouldReturnASettledOrderAsItIs() {
      // given
      var settled = completedOrder();
      given(repository.findByReference(SELL_ETH_FOR_USDT.idempotencyReference())).willReturn(Optional.of(settled));

      // when
      var recorded = handler.record(SELL_ETH_FOR_USDT);

      // then
      assertThat(recorded).isSameAs(settled);
    }

    @Test
    void shouldClaimAnOrderInFlightWhoseClaimEnded() {
      // given
      var order = newOrder();
      var claimed = order.claim(CLAIM_ENDED_CLOCK, CLAIM).venueOrder();
      given(repository.findByReference(SELL_ETH_FOR_USDT.idempotencyReference())).willReturn(Optional.of(order));
      given(repository.save(claimed)).willReturn(claimed);

      // when
      handler.record(SELL_ETH_FOR_USDT);

      // then
      then(repository).should().save(claimed);
    }

    @Test
    void shouldRefuseAnOrderAnotherDeliveryHolds() {
      // given
      var held = newOrder().claim(CLAIM_ENDED_CLOCK, CLAIM).venueOrder();
      given(repository.findByReference(SELL_ETH_FOR_USDT.idempotencyReference())).willReturn(Optional.of(held));

      // when / then
      assertThatThrownBy(() -> handler.record(SELL_ETH_FOR_USDT))
        .isInstanceOf(VenueOrderRaceException.class)
        .hasMessage("Venue Order %s is being placed by another delivery".formatted(held.idempotencyReference()));
    }

    @Test
    void shouldRefuseAReferenceReusedForAnotherOrder() {
      // given
      var other = aPlaceVenueOrder().amount(new CryptoAmount(new BigDecimal("0.7"), Asset.ETH)).build();
      given(repository.findByReference(other.idempotencyReference())).willReturn(Optional.of(newOrder()));

      // when / then
      assertThatThrownBy(() -> handler.record(other))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("Reference %s already names another Venue Order".formatted(other.idempotencyReference()));
      then(publisher).shouldHaveNoInteractions();
    }
  }

  @Test
  void shouldCommitTheAttemptWithAFreshClaim() {
    // given
    var order = newOrder();
    var attempted = order.recordPlacementAttempt(CLAIM_ENDED_CLOCK, CLAIM).venueOrder();
    given(repository.save(attempted)).willReturn(attempted);

    // when
    handler.recordPlacementAttempt(order);

    // then
    then(repository).should().save(attempted);
  }

  @Nested
  class WhenSettling {

    @Test
    void shouldCompleteTheOrderAndPublishItsResult() {
      // given
      var order = attemptedOrder(SELL_ETH_FOR_USDT);
      var expected = order.complete(SOME_FILL, CLAIM_ENDED_CLOCK);
      given(repository.findByPublicId(order.publicId())).willReturn(Optional.of(order));
      given(repository.save(expected.venueOrder())).willReturn(expected.venueOrder());

      // when
      handler.complete(order, SOME_FILL);

      // then
      then(repository).should().save(expected.venueOrder());
      then(publisher).should().publish(expected.event());
    }

    @Test
    void shouldFailTheOrderAndPublishItsResult() {
      // given
      var order = attemptedOrder(SELL_ETH_FOR_USDT);
      var expected = order.fail(SOME_REJECTION, CLAIM_ENDED_CLOCK);
      given(repository.findByPublicId(order.publicId())).willReturn(Optional.of(order));
      given(repository.save(expected.venueOrder())).willReturn(expected.venueOrder());

      // when
      handler.fail(order, SOME_REJECTION);

      // then
      then(repository).should().save(expected.venueOrder());
      then(publisher).should().publish(expected.event());
    }

    @Test
    void shouldChangeNothingWhenAnotherDeliverySettledItFirst() {
      // given
      var held = newOrder();
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(
        held.complete(SOME_FILL, CLAIM_ENDED_CLOCK).venueOrder()));

      // when
      handler.complete(held, SOME_FILL);

      // then
      then(repository).should().findByPublicId(held.publicId());
      then(repository).shouldHaveNoMoreInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAnOrderThatIsNotRecorded() {
      // given
      var held = newOrder();
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.fail(held, SOME_REJECTION))
        .isInstanceOf(VenueOrderNotFoundException.class)
        .hasMessage("No Venue Order %s is recorded".formatted(held.publicId()));
    }
  }

  @Nested
  class WhenGivingUpTheClaim {

    @Test
    void shouldGiveUpTheClaimThisDeliveryHolds() {
      // given
      var held = attemptedOrder(SELL_ETH_FOR_USDT);
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(held));

      // when
      handler.unclaim(held, false);

      // then
      then(repository).should().save(held.unclaim().venueOrder());
    }

    @Test
    void shouldForgetTheAttemptWhenTheVenueDidNotTakeIt() {
      // given
      var held = attemptedOrder(SELL_ETH_FOR_USDT);
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(held));

      // when
      handler.unclaim(held, true);

      // then
      then(repository).should().save(held.unclaim().venueOrder().forgetPlacementAttempt().venueOrder());
    }

    @Test
    void shouldLeaveAClaimAnotherDeliveryTookSince() {
      // given
      var held = newOrder();
      given(repository.findByPublicId(held.publicId())).willReturn(Optional.of(
        held.claim(CLAIM_ENDED_CLOCK, CLAIM).venueOrder()));

      // when
      handler.unclaim(held, false);

      // then
      then(repository).should().findByPublicId(held.publicId());
      then(repository).shouldHaveNoMoreInteractions();
    }
  }
}

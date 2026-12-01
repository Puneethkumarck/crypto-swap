package com.cryptoswap.venue.domain.venueorder;

import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.CLAIM;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SELL_ETH_FOR_USDT;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SOME_FILL;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SOME_REJECTION;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.attemptedOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.completedOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.newOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;

import com.cryptoswap.venue.domain.exceptions.PlacementNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueOrderUnsettledException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenuePlacement;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VenueOrderServiceTest {

  private static final IllegalStateException DOWN = new IllegalStateException("down");

  @Mock
  private VenueOrderCommandHandler commandHandler;

  @Mock
  private VenueOrders venue;

  @InjectMocks
  private VenueOrderService service;

  private VenueOrder recorded(VenueOrder order) {
    given(commandHandler.record(SELL_ETH_FOR_USDT)).willReturn(order);
    return order;
  }

  private VenueOrder givenAttemptRecorded(VenueOrder order) {
    var attempted = order.recordPlacementAttempt(CLAIM_ENDED_CLOCK, CLAIM).venueOrder();
    given(commandHandler.recordPlacementAttempt(order)).willReturn(attempted);
    return attempted;
  }

  @Test
  void shouldDoNothingForARequestThatHasSettled() {
    // given
    recorded(completedOrder());

    // when
    service.handle(SELL_ETH_FOR_USDT);

    // then
    then(commandHandler).should().record(SELL_ETH_FOR_USDT);
    then(commandHandler).shouldHaveNoMoreInteractions();
    then(venue).shouldHaveNoInteractions();
  }

  @Nested
  class WhenNoPlacementWasAttempted {

    @Test
    void shouldRecordTheAttemptThenPlaceAndCompleteIt() {
      // given
      var order = recorded(newOrder());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willReturn(new VenuePlacement.Placed(SOME_FILL));

      // when
      service.handle(SELL_ETH_FOR_USDT);

      // then
      var inOrder = inOrder(commandHandler, venue);
      then(commandHandler).should(inOrder).recordPlacementAttempt(order);
      then(venue).should(inOrder).place(order.order());
      then(commandHandler).should(inOrder).complete(attempted, SOME_FILL);
      then(venue).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldFailItWhenTheVenueRejectsIt() {
      // given
      var order = recorded(newOrder());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willReturn(new VenuePlacement.Rejected(SOME_REJECTION));

      // when
      service.handle(SELL_ETH_FOR_USDT);

      // then
      then(commandHandler).should().fail(attempted, SOME_REJECTION);
    }

    @Test
    void shouldFailItWhenTheVenueRefusesAFirstPlacementAsAPossibleDuplicate() {
      // given
      var order = recorded(newOrder());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willReturn(new VenuePlacement.RejectedMaybeDuplicate(SOME_REJECTION));

      // when
      service.handle(SELL_ETH_FOR_USDT);

      // then
      then(commandHandler).should().fail(attempted, SOME_REJECTION);
    }

    @Test
    void shouldForgetTheAttemptWhenTheVenueDoesNotTakeIt() {
      // given
      var order = recorded(newOrder());
      var attempted = givenAttemptRecorded(order);
      var failure = PlacementNotTakenException.of(order.publicId().toString(), DOWN);
      given(venue.place(order.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SELL_ETH_FOR_USDT)).isSameAs(failure);
      then(commandHandler).should().unclaim(attempted, true);
    }

    @Test
    void shouldLeaveItInFlightAndGiveUpItsClaimWhenTheVenueIsUnavailable() {
      // given
      var order = recorded(newOrder());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willThrow(VenueServerException.noAnswer("Binance", DOWN));

      // when / then
      assertThatThrownBy(() -> service.handle(SELL_ETH_FOR_USDT))
        .isInstanceOf(VenueOrderUnsettledException.class)
        .hasMessage("The Venue has not settled order %s: Binance did not answer".formatted(order.publicId()));
      then(commandHandler).should().record(SELL_ETH_FOR_USDT);
      then(commandHandler).should().recordPlacementAttempt(order);
      then(commandHandler).should().unclaim(attempted, false);
      then(commandHandler).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldLeaveItInFlightWhenTheVenueRefusesOurConfiguration() {
      // given
      var order = recorded(newOrder());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willThrow(VenueRefusedException.refused("Binance", 401, DOWN));

      // when / then
      assertThatThrownBy(() -> service.handle(SELL_ETH_FOR_USDT))
        .isInstanceOf(VenueOrderUnsettledException.class)
        .hasMessage(("The Venue has not settled order %s: Binance refused a request built from our configuration "
          + "with 401").formatted(order.publicId()));
      then(commandHandler).should().unclaim(attempted, false);
    }

    @Test
    void shouldKeepTheVenuesFailureWhenTheClaimCannotBeGivenUp() {
      // given
      var order = recorded(newOrder());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willThrow(VenueUnavailableException.unexpectedAnswer("not final"));
      var lost = new IllegalStateException("database lost");
      willThrow(lost).given(commandHandler).unclaim(attempted, false);

      // when / then
      assertThatThrownBy(() -> service.handle(SELL_ETH_FOR_USDT))
        .isInstanceOf(VenueOrderUnsettledException.class)
        .satisfies(thrown -> assertThat(thrown.getSuppressed()).containsExactly(lost));
    }

    @Test
    void shouldGiveUpItsClaimWhenTheAttemptCannotBeRecorded() {
      // given
      var order = recorded(newOrder());
      var lost = new IllegalStateException("database lost");
      given(commandHandler.recordPlacementAttempt(order)).willThrow(lost);

      // when / then
      assertThatThrownBy(() -> service.handle(SELL_ETH_FOR_USDT)).isSameAs(lost);
      then(commandHandler).should().unclaim(order, false);
      then(venue).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenAnEarlierDeliveryAttemptedThePlacement {

    @Test
    void shouldCompleteItFromTheOrderTheVenueHoldsWithoutPlacingAgain() {
      // given
      var order = recorded(attemptedOrder(SELL_ETH_FOR_USDT));
      given(venue.find(order.order())).willReturn(Optional.of(new VenuePlacement.Placed(SOME_FILL)));

      // when
      service.handle(SELL_ETH_FOR_USDT);

      // then
      then(venue).should().find(order.order());
      then(venue).shouldHaveNoMoreInteractions();
      then(commandHandler).should().complete(order, SOME_FILL);
    }

    @Test
    void shouldFailItWhenTheVenueReportsTheOrderRejected() {
      // given
      var order = recorded(attemptedOrder(SELL_ETH_FOR_USDT));
      given(venue.find(order.order())).willReturn(Optional.of(new VenuePlacement.Rejected(SOME_REJECTION)));

      // when
      service.handle(SELL_ETH_FOR_USDT);

      // then
      then(commandHandler).should().fail(order, SOME_REJECTION);
    }

    @Test
    void shouldPlaceItOnceWhenTheVenueHasNoOrderUnderItsId() {
      // given
      var order = recorded(attemptedOrder(SELL_ETH_FOR_USDT));
      given(venue.find(order.order())).willReturn(Optional.empty());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willReturn(new VenuePlacement.Placed(SOME_FILL));

      // when
      service.handle(SELL_ETH_FOR_USDT);

      // then
      var inOrder = inOrder(venue, commandHandler);
      then(venue).should(inOrder).find(order.order());
      then(commandHandler).should(inOrder).recordPlacementAttempt(order);
      then(venue).should(inOrder).place(order.order());
      then(commandHandler).should(inOrder).complete(attempted, SOME_FILL);
    }

    @Test
    void shouldLeaveItInFlightWhenTheVenueRefusesTheResendAsAPossibleDuplicate() {
      // given
      var order = recorded(attemptedOrder(SELL_ETH_FOR_USDT));
      given(venue.find(order.order())).willReturn(Optional.empty());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willReturn(new VenuePlacement.RejectedMaybeDuplicate(SOME_REJECTION));

      // when / then
      assertThatThrownBy(() -> service.handle(SELL_ETH_FOR_USDT))
        .isInstanceOf(VenueOrderUnsettledException.class)
        .hasMessage(("The Venue has not settled order %s: the Venue refused a placement an earlier attempt may have "
          + "made: %s").formatted(order.publicId(), SOME_REJECTION));
      then(commandHandler).should().unclaim(attempted, false);
    }

    @Test
    void shouldFailItWhenTheVenueRefusesTheResendForAnotherReason() {
      // given
      var order = recorded(attemptedOrder(SELL_ETH_FOR_USDT));
      given(venue.find(order.order())).willReturn(Optional.empty());
      var attempted = givenAttemptRecorded(order);
      given(venue.place(order.order())).willReturn(new VenuePlacement.Rejected(SOME_REJECTION));

      // when
      service.handle(SELL_ETH_FOR_USDT);

      // then
      then(commandHandler).should().fail(attempted, SOME_REJECTION);
    }

    @Test
    void shouldKeepTheEarlierAttemptWhenTheVenueDoesNotTakeTheResend() {
      // given
      var order = recorded(attemptedOrder(SELL_ETH_FOR_USDT));
      given(venue.find(order.order())).willReturn(Optional.empty());
      var attempted = givenAttemptRecorded(order);
      var failure = PlacementNotTakenException.of(order.publicId().toString(), DOWN);
      given(venue.place(order.order())).willThrow(failure);

      // when / then
      assertThatThrownBy(() -> service.handle(SELL_ETH_FOR_USDT)).isSameAs(failure);
      then(commandHandler).should().unclaim(attempted, false);
    }

    @Test
    void shouldLeaveItInFlightWithoutPlacingWhenTheLookUpFails() {
      // given
      var order = recorded(attemptedOrder(SELL_ETH_FOR_USDT));
      given(venue.find(order.order())).willThrow(VenueServerException.noAnswer("Binance", DOWN));

      // when / then
      assertThatThrownBy(() -> service.handle(SELL_ETH_FOR_USDT)).isInstanceOf(VenueOrderUnsettledException.class);
      then(commandHandler).should().unclaim(order, false);
      then(venue).shouldHaveNoMoreInteractions();
    }
  }
}

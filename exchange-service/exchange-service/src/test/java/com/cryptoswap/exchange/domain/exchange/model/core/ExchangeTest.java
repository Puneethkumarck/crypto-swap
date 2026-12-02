package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_RECEIVE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.CREATE_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_ACTION_SECRET_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_TIME;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ExchangeTest {

  @Nested
  class WhenCreated {

    @Test
    void shouldBeInWaitingWithItsDeadlineAndAskForItsWorkflow() {
      // given
      var expectedExchange = Exchange.builder()
        .publicId(SOME_EXCHANGE_ID)
        .version(null)
        .channel(Channel.WEB)
        .idempotencyKey(SOME_IDEMPOTENCY_KEY)
        .pair(BTC_ETH)
        .side(Side.SEND)
        .sendAmount(cryptoAmount("0.5", Asset.BTC))
        .receiveAmount(cryptoAmount("9.93905", Asset.ETH))
        .recipientAddress(SOME_RECIPIENT_ADDRESS)
        .refundAddress(SOME_REFUND_ADDRESS)
        .email(SOME_EMAIL)
        .actionSecretHash(SOME_ACTION_SECRET_HASH)
        .depositAddress(SOME_DEPOSIT_ADDRESS)
        .depositDeadline(SOME_DEPOSIT_DEADLINE)
        .createdAt(SOME_CREATION_TIME)
        .stageHistory(List.of(StageHistory.newStage(Exchange.Stage.AWAITING_DEPOSIT, SOME_CREATION_TIME)))
        .id(UUID.randomUUID())
        .build();
      var expected = new ExchangeChangeResult(expectedExchange,
        new ExchangeCreated(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE));

      // when
      var actual = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().ignoringFields("exchange.id").isEqualTo(expected);
    }

    @Test
    void shouldTakeTheAmountsFromTheEstimateOnTheSideEntered() {
      // given
      var created = new NewExchange(SOME_EXCHANGE_ID, CREATE_EXCHANGE, BTC_ETH_RECEIVE_ESTIMATE, SOME_DEPOSIT_ADDRESS);
      var expected = new Amounts(Side.RECEIVE, cryptoAmount("0.50306588", Asset.BTC), cryptoAmount("10", Asset.ETH));

      // when
      var actual = Exchange.createNew(created, SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();

      // then
      assertThat(new Amounts(actual.side(), actual.sendAmount(), actual.receiveAmount())).isEqualTo(expected);
    }

    @Test
    void shouldKeepTimesToTheMicrosecond() {
      // given
      var clock = Clock.fixed(Instant.parse("2026-12-02T10:15:30.123456789Z"), ZoneOffset.UTC);
      var expected = new Times(Instant.parse("2026-12-02T10:15:30.123456Z"),
        Instant.parse("2026-12-03T10:15:30.123456Z"));

      // when
      var actual = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, clock).exchange();

      // then
      assertThat(new Times(actual.createdAt(), actual.depositDeadline())).isEqualTo(expected);
    }

    @Test
    void shouldHaveATimeOrderedInternalId() {
      // when
      var actual = createdExchange();

      // then
      assertThat(actual.id().version()).isEqualTo(7);
    }

    @Test
    void shouldShowStatusWaiting() {
      // when
      var actual = createdExchange().status();

      // then
      assertThat(actual).isEqualTo(Exchange.Status.WAITING);
    }

    @Test
    void shouldNameItsPublicIdAsItsIdentifier() {
      // when
      var actual = createdExchange().getIdentifier();

      // then
      assertThat(actual).isEqualTo(SOME_EXCHANGE_ID);
    }
  }

  @Nested
  class ExchangeIdTests {

    @Test
    void shouldBeARandomUuid() {
      // when
      var actual = Exchange.newExchangeId();

      // then
      assertThat(new VersionAndVariant(actual.version(), actual.variant())).isEqualTo(new VersionAndVariant(4, 2));
    }

    @Test
    void shouldNotRepeat() {
      // given
      var first = Exchange.newExchangeId();

      // when
      var actual = Exchange.newExchangeId();

      // then
      assertThat(actual).isNotEqualTo(first);
    }
  }

  @Nested
  class StageToStatusTests {

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldMapEveryStageToExactlyOneStatus(Exchange.Stage stage) {
      // when
      var actual = stage.status();

      // then
      assertThat(actual).isNotNull();
    }

    @Test
    void shouldMapEachStageToItsStatus() {
      // given
      var expected = Map.of(Exchange.Stage.AWAITING_DEPOSIT, Exchange.Status.WAITING);

      // when
      var actual = Arrays.stream(Exchange.Stage.values())
        .collect(Collectors.toMap(stage -> stage, Exchange.Stage::status));

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldMarkOnlyFinishedAndRefundedFinal() {
      // when
      var actual = Arrays.stream(Exchange.Status.values()).filter(Exchange.Status::isFinalState)
        .collect(Collectors.toSet());

      // then
      assertThat(actual).containsOnly(Exchange.Status.FINISHED, Exchange.Status.REFUNDED);
    }
  }

  @Nested
  class TransitionTests {

    // The Stage changes the record allows; any change missing here and listed in the table, or the
    // other way round, fails the test.
    private static final Set<StateMachine.Transition<Exchange.Stage>> LISTED = Set.of();

    @Test
    void shouldListExactlyTheAllowedStageChanges() {
      // when
      var actual = Exchange.STATE_MACHINE.transitions();

      // then
      assertThat(actual).isEqualTo(LISTED);
    }

    @Test
    void shouldRefuseEveryStageChangeNotListed() {
      // given
      var exchange = createdExchange();
      var notListed = Arrays.stream(Exchange.Stage.values())
        .filter(target -> !LISTED.contains(new StateMachine.Transition<>(exchange.getCurrentState(), target)))
        .toList();

      // when
      var refused = notListed.stream().filter(target -> refuses(exchange, target)).toList();

      // then
      assertThat(refused).isEqualTo(notListed);
    }

    @Test
    void shouldSayWhichChangeWasRefused() {
      // given
      var exchange = createdExchange();

      // when / then
      assertThatThrownBy(() -> Exchange.STATE_MACHINE.getTransitionAction(exchange, Exchange.Stage.AWAITING_DEPOSIT))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from AWAITING_DEPOSIT to AWAITING_DEPOSIT".formatted(SOME_EXCHANGE_ID));
    }

    private static boolean refuses(Exchange exchange, Exchange.Stage target) {
      try {
        Exchange.STATE_MACHINE.getTransitionAction(exchange, target);
        return false;
      } catch (ExchangeStateMachineException e) {
        return true;
      }
    }
  }

  @Nested
  class WhenBuiltWrong {

    @Test
    void shouldRefuseAnEmptyStageHistory() {
      // given
      var builder = createdExchange().toBuilder().stageHistory(List.of());

      // when / then
      assertThatThrownBy(builder::build)
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("An Exchange has at least one Stage");
    }
  }

  private record Amounts(Side side, CryptoAmount send, CryptoAmount receive) {
  }

  private record Times(Instant createdAt, Instant depositDeadline) {
  }

  private record VersionAndVariant(int version, int variant) {
  }
}

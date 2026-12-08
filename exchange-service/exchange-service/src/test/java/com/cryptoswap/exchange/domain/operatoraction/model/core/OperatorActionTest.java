package com.cryptoswap.exchange.domain.operatoraction.model.core;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.BTC_ETH_CREATION;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_OPERATOR_ACTION;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OperatorActionTest {

  @Test
  void shouldRecordAnActionAtTheClocksTimeToTheMicrosecond() {
    // when
    var actual = OperatorAction.record(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION, SOME_REASON,
      SOME_ACTION_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(SOME_OPERATOR_ACTION);
  }

  @Test
  void shouldRecordAnActionWithoutAKey() {
    // when
    var actual = OperatorAction.record(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION, SOME_REASON,
      SOME_ACTION_CLOCK);

    // then
    assertThat(actual.idempotencyKey()).isNull();
  }

  @Test
  void shouldRecordAKeyedActionWithItsKey() {
    // when
    var actual = OperatorAction.keyed(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION, SOME_REASON,
      "ops-1", SOME_ACTION_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId")
      .isEqualTo(new OperatorAction(SOME_OPERATOR_ACTION.id(), SOME_OPERATOR_ACTION.publicId(),
        SOME_OPERATOR_ACTION.operator(), SOME_OPERATOR_ACTION.action(), SOME_OPERATOR_ACTION.subject(),
        SOME_OPERATOR_ACTION.reason(), SOME_OPERATOR_ACTION.actedAt(), "ops-1"));
  }

  @Test
  void shouldGiveAnActionAPublicIdApartFromItsId() {
    // when
    var actual = OperatorAction.record(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION, SOME_REASON,
      SOME_ACTION_CLOCK);

    // then
    assertThat(actual.publicId()).isNotEqualTo(actual.id());
  }

  @Test
  void shouldGiveEveryActionItsOwnIds() {
    // given
    var first = OperatorAction.record(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION, SOME_REASON,
      SOME_ACTION_CLOCK);

    // when
    var second = OperatorAction.record(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION, SOME_REASON,
      SOME_ACTION_CLOCK);

    // then
    assertThat(second.id()).isNotEqualTo(first.id());
    assertThat(second.publicId()).isNotEqualTo(first.publicId());
  }

  @Test
  void shouldAcceptAReferenceOfSixtyFourCharacters() {
    // when
    var actual = new OperatorActionSubject(SubjectType.CREATION, "a".repeat(64));

    // then
    assertThat(actual.reference()).hasSize(64);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
  void shouldRefuseABlankOrTooLongReference(String reference) {
    // when / then
    assertThatThrownBy(() -> new OperatorActionSubject(SubjectType.CREATION, reference))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A subject reference is 1 to 64 characters, not blank");
  }
}

package com.cryptoswap.exchange.application.controller.ops.mapper;

import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_ALL;
import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedScope;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.ALL_CREATION;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_PUBLIC_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_TIME_IN_MICROS;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_OPERATOR_ACTION;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.CreationPauseResponse;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class OpsMapperTest {

  private final OpsMapper mapper = Mappers.getMapper(OpsMapper.class);

  @Test
  void shouldMapARequestNamingBothSidesToThePair() {
    // when
    var actual = mapper.toScope(PAUSE_BTC_ETH);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_SCOPE);
  }

  @Test
  void shouldMapARequestNamingNeitherSideToAllPairs() {
    // when
    var actual = mapper.toScope(PAUSE_ALL);

    // then
    assertThat(actual).isEqualTo(CreationScope.ALL);
  }

  @Test
  void shouldMapTheSubjectOfARead() {
    // when
    var actual = mapper.toSubject(SubjectType.CREATION, "ALL");

    // then
    assertThat(actual).isEqualTo(ALL_CREATION);
  }

  @Test
  void shouldMapAnExchangeSubjectToItsExchangeId() {
    // when
    var actual = mapper.toSubject(SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString());

    // then
    assertThat(actual).isEqualTo(new OperatorActionSubject(
      com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString()));
  }

  @Test
  void shouldTakeTheOperatorFromTheKeysEntry() {
    // when
    var actual = mapper.toUserDetails(new Operator(ALICE));

    // then
    assertThat(actual).isEqualTo(ALICE_USER);
  }

  @Test
  void shouldMapAPausedPairWithWhoPausedItWhyAndWhen() {
    // when
    var actual = mapper.toResponse(pausedScope(BTC_ETH_SCOPE));

    // then
    assertThat(actual).isEqualTo(new CreationPauseResponse(Asset.BTC, Asset.ETH, ALICE, SOME_REASON,
      SOME_ACTION_TIME_IN_MICROS));
  }

  @Test
  void shouldMapAllPairsPausedWithNeitherSide() {
    // when
    var actual = mapper.toResponse(pausedScope(CreationScope.ALL));

    // then
    assertThat(actual).isEqualTo(new CreationPauseResponse(null, null, ALICE, SOME_REASON,
      SOME_ACTION_TIME_IN_MICROS));
  }

  @Test
  void shouldMapAnOperatorActionWithItsPublicIdNeverItsStorageKey() {
    // when
    var actual = mapper.toResponse(SOME_OPERATOR_ACTION);

    // then
    assertThat(actual).isEqualTo(new OperatorActionResponse(SOME_ACTION_PUBLIC_ID, ALICE,
      OperatorActionType.PAUSE_CREATION,
      SubjectType.CREATION, "BTC-ETH", SOME_REASON, SOME_ACTION_TIME_IN_MICROS));
  }
}

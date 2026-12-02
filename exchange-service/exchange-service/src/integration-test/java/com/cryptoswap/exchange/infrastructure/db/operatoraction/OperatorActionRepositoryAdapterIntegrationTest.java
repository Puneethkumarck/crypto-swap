package com.cryptoswap.exchange.infrastructure.db.operatoraction;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.ALL_CREATION;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.BTC_ETH_ACTIONS_QUERY;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.BTC_ETH_CREATION;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_TIME_IN_MICROS;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.OperatorActionPage;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.github.f4b6a3.uuid.UuidCreator;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class OperatorActionRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final OperatorActionRepository actions;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  OperatorActionRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, OperatorActionRepository actions,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.actions = actions;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void clearActions() {
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Test
  void shouldReadBackASubjectsActionsNewestFirst() {
    // given
    var pause = action(ALICE_USER, OperatorActionType.PAUSE_CREATION, 0);
    var resume = action(BOB_USER, OperatorActionType.RESUME_CREATION, 1);
    var otherSubject = new OperatorAction(UuidCreator.getTimeOrderedEpoch(), ALICE_USER,
      OperatorActionType.PAUSE_CREATION, ALL_CREATION, SOME_REASON, SOME_ACTION_TIME_IN_MICROS.plusSeconds(2));
    List.of(pause, resume, otherSubject).forEach(actions::save);

    // when
    var actual = actions.find(BTC_ETH_ACTIONS_QUERY);

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new OperatorActionPage(List.of(resume, pause), 0, 20, 2));
  }

  @Test
  void shouldReadOnePageAtATime() {
    // given
    var first = action(ALICE_USER, OperatorActionType.PAUSE_CREATION, 0);
    var second = action(BOB_USER, OperatorActionType.RESUME_CREATION, 1);
    var third = action(ALICE_USER, OperatorActionType.PAUSE_CREATION, 2);
    List.of(first, second, third).forEach(actions::save);

    // when
    var actual = actions.find(new ListOperatorActionsQuery(BTC_ETH_CREATION, 1, 2));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new OperatorActionPage(List.of(first), 1, 2, 3));
  }

  @Test
  void shouldFindNothingForASubjectNothingWasDoneTo() {
    // when
    var actual = actions.find(BTC_ETH_ACTIONS_QUERY);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new OperatorActionPage(List.of(), 0, 20, 0));
  }

  @Test
  void shouldOrderActionsOfTheSameMicrosecondByTheirIds() {
    // given
    var earlier = action(ALICE_USER, OperatorActionType.PAUSE_CREATION, 0);
    var later = action(BOB_USER, OperatorActionType.RESUME_CREATION, 0);
    List.of(later, earlier).forEach(actions::save);

    // when
    var actual = actions.find(BTC_ETH_ACTIONS_QUERY);

    // then
    assertThat(actual.items()).usingRecursiveComparison().isEqualTo(List.of(later, earlier));
  }

  private static OperatorAction action(UserDetails operator,
    OperatorActionType type, long secondsAfter) {
    return new OperatorAction(UuidCreator.getTimeOrderedEpoch(), operator, type, BTC_ETH_CREATION, SOME_REASON,
      SOME_ACTION_TIME_IN_MICROS.plus(Duration.ofSeconds(secondsAfter)));
  }
}

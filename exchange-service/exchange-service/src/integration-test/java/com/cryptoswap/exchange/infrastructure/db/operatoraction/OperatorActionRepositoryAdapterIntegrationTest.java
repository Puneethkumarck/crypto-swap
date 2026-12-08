package com.cryptoswap.exchange.infrastructure.db.operatoraction;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.ALL_CREATION;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.BTC_ETH_ACTIONS_QUERY;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.BTC_ETH_CREATION;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_TIME_IN_MICROS;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.keyedOperatorAction;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.operatorAction;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.OperatorActionPage;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Objects;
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

  private static final OperatorActionSubject SOME_EXCHANGE_SUBJECT = new OperatorActionSubject(SubjectType.EXCHANGE,
    "5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final OperatorActionSubject OTHER_EXCHANGE_SUBJECT = new OperatorActionSubject(SubjectType.EXCHANGE,
    "6a1d3b8f-4c2e-4d9f-8b7a-3e8c9f2d5b01");

  @BeforeEach
  void clearActions() {
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Test
  void shouldRecordAKeyedActionOnce() {
    // given
    var first = actions.recordOnce(keyedOperatorAction(OperatorActionType.LINK_KYC_DOCUMENT, SOME_EXCHANGE_SUBJECT,
      "kyc-1"));

    // when
    var second = actions.recordOnce(keyedOperatorAction(OperatorActionType.LINK_KYC_DOCUMENT, SOME_EXCHANGE_SUBJECT,
      "kyc-1"));

    // then
    assertThat(List.of(first, second)).containsExactly(true, false);
    assertThat(countOf(SOME_EXCHANGE_SUBJECT)).isEqualTo(1);
  }

  @Test
  void shouldRefuseAKeyRecordedWithAnotherReason() {
    // given
    actions.recordOnce(keyedOperatorAction(OperatorActionType.LINK_KYC_DOCUMENT, SOME_EXCHANGE_SUBJECT, "kyc-1"));
    var other = keyedOperatorAction(OperatorActionType.LINK_KYC_DOCUMENT, SOME_EXCHANGE_SUBJECT, "kyc-1");
    var otherReason = new OperatorAction(other.id(), other.publicId(), other.operator(), other.action(),
      other.subject(), "Another reason", other.actedAt(), other.idempotencyKey());

    // when / then
    assertThatThrownBy(() -> actions.recordOnce(otherReason))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("The Idempotency-Key kyc-1 was already used for a different request");
    assertThat(countOf(SOME_EXCHANGE_SUBJECT)).isEqualTo(1);
  }

  @Test
  void shouldRecordTheSameKeyOnceForEachSubject() {
    // given
    actions.recordOnce(keyedOperatorAction(OperatorActionType.LINK_KYC_DOCUMENT, SOME_EXCHANGE_SUBJECT, "kyc-1"));

    // when
    actions.recordOnce(keyedOperatorAction(OperatorActionType.LINK_KYC_DOCUMENT, OTHER_EXCHANGE_SUBJECT, "kyc-1"));

    // then
    assertThat(List.of(countOf(SOME_EXCHANGE_SUBJECT), countOf(OTHER_EXCHANGE_SUBJECT))).isEqualTo(List.of(1, 1));
  }

  @Test
  void shouldRecordEveryActionWithoutAKey() {
    // given
    actions.save(operatorAction(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS));

    // when
    actions.save(operatorAction(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS));

    // then
    assertThat(countOf(BTC_ETH_CREATION)).isEqualTo(2);
  }

  private int countOf(OperatorActionSubject subject) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_operator_action where subject_type = ? and subject = ?", Integer.class,
      subject.type().name(), subject.reference()));
  }

  @Test
  void shouldReadBackASubjectsActionsNewestFirst() {
    // given
    var pause = operatorAction(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS);
    var resume = operatorAction(BOB_USER, OperatorActionType.RESUME_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS.plusSeconds(1));
    var otherSubject = operatorAction(ALICE_USER, OperatorActionType.PAUSE_CREATION, ALL_CREATION,
      SOME_ACTION_TIME_IN_MICROS.plusSeconds(2));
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
    var first = operatorAction(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS);
    var second = operatorAction(BOB_USER, OperatorActionType.RESUME_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS.plusSeconds(1));
    var third = operatorAction(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS.plusSeconds(2));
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
    var earlier = operatorAction(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS);
    var later = operatorAction(BOB_USER, OperatorActionType.RESUME_CREATION, BTC_ETH_CREATION,
      SOME_ACTION_TIME_IN_MICROS);
    List.of(later, earlier).forEach(actions::save);

    // when
    var actual = actions.find(BTC_ETH_ACTIONS_QUERY);

    // then
    assertThat(actual.items()).usingRecursiveComparison().isEqualTo(List.of(later, earlier));
  }
}

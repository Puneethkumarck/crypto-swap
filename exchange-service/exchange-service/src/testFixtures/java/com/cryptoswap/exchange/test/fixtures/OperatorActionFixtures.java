package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class OperatorActionFixtures {

  // Past the microsecond, so a test sees that the time is truncated.
  public static final Instant SOME_ACTION_TIME = Instant.parse("2026-12-02T14:05:10.123456789Z");
  public static final Instant SOME_ACTION_TIME_IN_MICROS = Instant.parse("2026-12-02T14:05:10.123456Z");
  public static final Clock SOME_ACTION_CLOCK = Clock.fixed(SOME_ACTION_TIME, ZoneOffset.UTC);

  public static final String SOME_REASON = "Venue outage";
  public static final OperatorActionSubject BTC_ETH_CREATION = new OperatorActionSubject(SubjectType.CREATION,
    "BTC-ETH");
  public static final OperatorActionSubject ALL_CREATION = new OperatorActionSubject(SubjectType.CREATION, "ALL");
  public static final ListOperatorActionsQuery BTC_ETH_ACTIONS_QUERY = new ListOperatorActionsQuery(
    BTC_ETH_CREATION, 0, ListOperatorActionsQuery.DEFAULT_SIZE);

  public static final UUID SOME_ACTION_ID = UUID.fromString("019ae0a1-2b3c-7d4e-8f50-61728394a5b6");
  public static final UUID SOME_ACTION_PUBLIC_ID = UUID.fromString("019ae0a1-2b3c-7d4e-8f50-61728394a5b7");

  // ops-alice's pause of BTC to ETH for a Venue outage, at SOME_ACTION_TIME_IN_MICROS.
  public static final OperatorAction SOME_OPERATOR_ACTION = new OperatorAction(SOME_ACTION_ID,
    SOME_ACTION_PUBLIC_ID, ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_CREATION, SOME_REASON,
    SOME_ACTION_TIME_IN_MICROS);

  // An action with time-ordered ids of its own and SOME_REASON, taken by the operator on the subject at the
  // time given, which is already to the microsecond.
  public static OperatorAction operatorAction(UserDetails operator, OperatorActionType type,
    OperatorActionSubject subject, Instant actedAt) {
    return OperatorAction.record(operator, type, subject, SOME_REASON, Clock.fixed(actedAt, ZoneOffset.UTC));
  }
}

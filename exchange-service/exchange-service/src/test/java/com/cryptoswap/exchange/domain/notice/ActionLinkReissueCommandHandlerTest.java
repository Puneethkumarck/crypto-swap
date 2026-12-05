package com.cryptoswap.exchange.domain.notice;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_ACTION_LINK_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUED_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_MESSAGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.orderedReissue;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.sentReissue;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// The writes of a reissue (#43): the order with its operator action, then its outcome.
@ExtendWith(MockitoExtension.class)
class ActionLinkReissueCommandHandlerTest {

  @Mock
  private ActionLinkReissueRepository reissues;
  @Mock
  private OperatorActionRepository actions;

  private ActionLinkReissueCommandHandler handler;

  @BeforeEach
  void createHandler() {
    handler = new ActionLinkReissueCommandHandler(reissues, actions, SOME_ACTION_CLOCK);
  }

  @Test
  void shouldRecordTheOrderAndItsOperatorAction() {
    // given
    var ordered = orderedReissue(SOME_REISSUED_EXCHANGE_ID);

    // when
    handler.order(SOME_REISSUED_EXCHANGE_ID, SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER);

    // then
    then(reissues).should().order(ordered);
    then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.record(ALICE_USER,
      OperatorActionType.REISSUE_ACTION_LINK, new OperatorActionSubject(SubjectType.EXCHANGE,
        SOME_EXCHANGE_ID.toString()),
      SOME_REISSUE_REASON, SOME_ACTION_CLOCK), "id", "publicId"));
  }

  @Test
  void shouldRecordTheOutcome() {
    // when
    handler.settle(orderedReissue(SOME_REISSUED_EXCHANGE_ID), new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID));

    // then
    then(reissues).should().settle(sentReissue(SOME_REISSUED_EXCHANGE_ID));
  }
}

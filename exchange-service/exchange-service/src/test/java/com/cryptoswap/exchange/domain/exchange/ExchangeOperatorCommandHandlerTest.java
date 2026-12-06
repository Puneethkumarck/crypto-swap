package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_OPERATOR_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.operatorRefundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// An operator's Refund Address (#42), written with its operator action in one transaction (ADR-0026).
@ExtendWith(MockitoExtension.class)
class ExchangeOperatorCommandHandlerTest {

  private static final OperatorAction SET_BY_ALICE = OperatorAction.record(ALICE_USER,
    OperatorActionType.SET_REFUND_ADDRESS, new OperatorActionSubject(SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString()),
    SOME_OPERATOR_REFUND_REASON, SOME_ACTION_CLOCK);

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private OperatorActionRepository actions;
  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private ExchangeOperatorCommandHandler handler;

  @BeforeEach
  void createHandler() {
    handler = new ExchangeOperatorCommandHandler(exchanges, actions, publisher, SOME_ACTION_CLOCK);
  }

  @Test
  void shouldAnswerTheExchangeWithTheOperatorsRefundAddress() {
    // given
    var pending = refundAddressMissingExchange();
    var expected = pending.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(exchanges.save(expected)).willReturn(expected);

    // when
    var actual = handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldTellTheWorkflowAndRecordTheActionForAnExchangeWaitingForAnAddress() {
    // given
    var pending = refundAddressMissingExchange();
    var set = pending.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(exchanges.save(set)).willReturn(set);

    // when
    handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    then(publisher).should().publish(new RefundAddressGiven(SOME_EXCHANGE_ID));
    then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(SET_BY_ALICE, "id", "publicId"));
  }

  @Test
  void shouldRecordTheActionAndPublishNothingBeforeARefundIsDue() {
    // given
    var created = createdExchange();
    var set = created.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
    given(exchanges.save(set)).willReturn(set);

    // when
    handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    then(publisher).shouldHaveNoInteractions();
    then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(SET_BY_ALICE, "id", "publicId"));
  }

  @Test
  void shouldAnswerAReplayFoundInTheTransactionWithTheExchangeAsItIs() {
    // given
    var set = operatorRefundAddressGivenExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(set));

    // when
    var actual = handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(set);
  }

  @Test
  void shouldWriteNothingForAReplay() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(operatorRefundAddressGivenExchange()));

    // when
    handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    then(exchanges).shouldHaveNoMoreInteractions();
    then(actions).shouldHaveNoInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  // The Workflow requested the refund after the service checked the Stage.
  @Test
  void shouldRefuseAnAddressOnceTheRefundIsRequestedMeanwhile() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundingExchange()));

    // when / then
    assertThatThrownBy(() -> handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER))
      .isInstanceOf(RefundAddressNotSettableException.class)
      .hasMessage("Exchange %s takes no Refund Address now".formatted(SOME_EXCHANGE_ID));
    then(actions).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeNoOneHas() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
  }
}

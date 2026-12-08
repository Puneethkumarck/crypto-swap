package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_DELAY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_TIME;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMovingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.RefundRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefundActivitiesImplTest {

  private static final ResultWait REFUND_WAIT = new ResultWait(SOME_REFUND_REFERENCE, SOME_REFUND_TIMEOUT);

  @Mock
  private RefundRequester refundRequester;
  @Mock
  private ExchangeCommandHandler commandHandler;
  @Mock
  private ExchangeQueryHandler queryHandler;

  private RefundActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new RefundActivitiesImpl(refundRequester, commandHandler, queryHandler, SOME_HOLDING_MOVE_DELAY,
      Mappers.getMapper(TransferSignalMapper.class));
  }

  @Test
  void shouldRequestTheRefundAndSayWhatToWaitFor() {
    // given
    given(refundRequester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON)).willReturn(Optional.of(REFUND_WAIT));

    // when
    var actual = activities.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isEqualTo(REFUND_WAIT);
  }

  @Test
  void shouldGiveWhenTheMoveToTheHoldingWalletIsDue() {
    // given
    given(queryHandler.get(SOME_EXCHANGE_ID)).willReturn(refundAddressMissingExchange());

    // when
    var actual = activities.holdingMoveDueAt(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(SOME_HOLDING_MOVE_TIME);
  }

  @Test
  void shouldGiveNoDueTimeOutsideRefundPending() {
    // given
    given(queryHandler.get(SOME_EXCHANGE_ID)).willReturn(holdingMovingExchange());

    // when
    var actual = activities.holdingMoveDueAt(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldGiveNoWaitWhenNoRefundTransferWasRequested() {
    // given
    given(refundRequester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON)).willReturn(Optional.empty());

    // when
    var actual = activities.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldGiveNoWaitOnceStoppedForAnUnrequestedRefund() {
    // given
    given(commandHandler.refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, "cause")).willReturn(
      Optional.empty());

    // when
    var actual = activities.refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, "cause");

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldApplyTheResultWithItsHashAndFee() {
    // given
    var signal = new TransferSignal(SOME_REFUND_REFERENCE, TransferOutcome.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());

    // when
    activities.applyRefund(SOME_EXCHANGE_ID, signal);

    // then
    then(commandHandler).should().applyRefund(SOME_EXCHANGE_ID, COMPLETED_REFUND);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.refundTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().refundTimedOut(SOME_EXCHANGE_ID);
  }
}

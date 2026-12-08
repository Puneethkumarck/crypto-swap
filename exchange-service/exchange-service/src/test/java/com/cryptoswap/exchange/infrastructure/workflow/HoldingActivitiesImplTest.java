package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.COMPLETED_HOLDING_MOVE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.HoldingMoveRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HoldingActivitiesImplTest {

  private static final HoldingMoveStart MOVE_REQUESTED = HoldingMoveStart.requested(
    new ResultWait(SOME_HOLDING_MOVE_REFERENCE, SOME_REFUND_TIMEOUT));

  @Mock
  private HoldingMoveRequester moveRequester;
  @Mock
  private ExchangeCommandHandler commandHandler;

  private HoldingActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new HoldingActivitiesImpl(moveRequester, commandHandler,
      Mappers.getMapper(TransferSignalMapper.class));
  }

  @Test
  void shouldRequestTheMoveAndSayWhatWasDecided() {
    // given
    given(moveRequester.requestMove(SOME_EXCHANGE_ID)).willReturn(MOVE_REQUESTED);

    // when
    var actual = activities.requestMove(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(MOVE_REQUESTED);
  }

  @Test
  void shouldStopForAnOperatorOnceTheRequestFailedForGood() {
    // given
    given(commandHandler.holdingMoveUnrequested(SOME_EXCHANGE_ID, "503")).willReturn(HoldingMoveStart.stopped());

    // when
    var actual = activities.moveUnrequested(SOME_EXCHANGE_ID, "503");

    // then
    assertThat(actual).isEqualTo(HoldingMoveStart.stopped());
  }

  @Test
  void shouldApplyTheResultAndSayWhetherTheMoveCompleted() {
    // given
    given(commandHandler.applyHoldingMove(SOME_EXCHANGE_ID, COMPLETED_HOLDING_MOVE)).willReturn(true);
    var signal = new TransferSignal(SOME_HOLDING_MOVE_REFERENCE, TransferOutcome.COMPLETED, SOME_HOLDING_MOVE_HASH,
      SOME_HOLDING_MOVE_NETWORK_FEE.value(), SOME_HOLDING_MOVE_NETWORK_FEE.asset());

    // when
    var actual = activities.applyMove(SOME_EXCHANGE_ID, signal);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.moveTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().holdingMoveTimedOut(SOME_EXCHANGE_ID);
  }
}

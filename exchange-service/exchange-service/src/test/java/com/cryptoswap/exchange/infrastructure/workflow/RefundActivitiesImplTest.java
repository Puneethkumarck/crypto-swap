package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnavailableExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.RefundRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
    activities = new RefundActivitiesImpl(refundRequester, commandHandler, queryHandler,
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

  @ParameterizedTest
  @MethodSource("refundPendingCases")
  void shouldSayWhetherTheExchangeIsInRefundPending(Exchange exchange, boolean expected) {
    // given
    given(queryHandler.get(SOME_EXCHANGE_ID)).willReturn(exchange);

    // when
    var actual = activities.isRefundPending(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  static Stream<Arguments> refundPendingCases() {
    return Stream.of(
      Arguments.of(refundAddressMissingExchange(), true),
      Arguments.of(refundAddressGivenExchange(), true),
      Arguments.of(refundUnavailableExchange(), false),
      Arguments.of(refundUnrequestedExchange(), false),
      Arguments.of(refundingExchange(), false));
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

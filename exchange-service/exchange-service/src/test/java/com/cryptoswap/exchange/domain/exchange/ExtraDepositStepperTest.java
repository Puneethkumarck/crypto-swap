package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.SOME_COOLDOWN_REFUND_FEE;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreenedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreeningCooldownDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExtraDepositStepperTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private RefundFeeProvider refundFees;
  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private ExtraDepositStepper stepper;

  @Test
  void shouldReadTheFeeBeforeRefundingAScreenedBtcCooldownDeposit() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreenedCooldownDeposit(finishedCoolingExchange())));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_COOLDOWN_REFUND_FEE);
    given(commandHandler.nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE))).willReturn(ExtraDepositStep.WAITING_FOR_A_CHANGE);

    // when
    var actual = stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    assertThat(actual).isEqualTo(ExtraDepositStep.WAITING_FOR_A_CHANGE);
  }

  @Test
  void shouldAnswerAnUnusableFeeAsRefused() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreenedCooldownDeposit(finishedCoolingExchange())));
    given(refundFees.refundFeeOf(Asset.BTC)).willThrow(DependencyRefusedException.unusableAnswer("custody-service",
      "no fee", null));

    // when
    stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    then(commandHandler).should().nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, RefundFeeQuote.REFUSED);
  }

  @Test
  void shouldAnswerAnUnavailableFeeReadAsRefusedSoAnOperatorCanAct() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreenedCooldownDeposit(finishedCoolingExchange())));
    given(refundFees.refundFeeOf(Asset.BTC)).willThrow(DependencyUnavailableException.of("custody-service", 503,
      new IllegalStateException("down")));

    // when
    stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    then(commandHandler).should().nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, RefundFeeQuote.REFUSED);
  }

  @Test
  void shouldNotReadTheFeeWhenNoRefundIsDue() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreeningCooldownDeposit(finishedCoolingExchange())));

    // when
    stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    then(refundFees).shouldHaveNoInteractions();
    then(commandHandler).should().nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ);
  }
}

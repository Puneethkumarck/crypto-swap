package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withClosedAndDroppedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withReopenedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExtraDepositResultsTest {

  private static final String REFERENCE = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID)
    + ":DEPOSIT:1";

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private ExtraDepositWorkflowSignals signals;
  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private ExtraDepositResults results;

  private static Exchange opened() {
    var exchange = createdExchange();
    return new ExchangeStateUpdater().apply(exchange, exchange.depositSteps(wrongAssetSeen(0), REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK)).getLast().exchange();
  }

  @Test
  void shouldSendAPostingResultToTheWorkflowOfTheTransferItNames() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(opened()));

    // when
    var actual = results.postingResult(SOME_EXCHANGE_ID, REFERENCE, PostingOutcome.POSTED);

    // then
    assertThat(actual).isTrue();
    then(signals).should().postingResult(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, REFERENCE, PostingOutcome.POSTED);
  }

  @Test
  void shouldApplyAPostingResultOfARecordAnOperatorClosedWithNoWorkflow() {
    // given
    var reference = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":DROPPED:1";
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withClosedAndDroppedExtraDeposit(createdExchange())));

    // when
    var actual = results.postingResult(SOME_EXCHANGE_ID, reference, PostingOutcome.POSTED);

    // then
    assertThat(actual).isTrue();
    then(commandHandler).should().applyExtraDepositPosting(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference,
      PostingOutcome.POSTED);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldApplyTheDepositPostingResultOfAReopenedRecordWithNoWorkflow() {
    // given
    var reference = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":DEPOSIT:1";
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withReopenedExtraDeposit(finishedCoolingExchange())));

    // when
    var actual = results.postingResult(SOME_EXCHANGE_ID, reference, PostingOutcome.REFUSED);

    // then
    assertThat(actual).isTrue();
    then(commandHandler).should().applyExtraDepositPosting(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference,
      PostingOutcome.REFUSED);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDropAPostingResultAClosedRecordDoesNotAwait() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withClosedAndDroppedExtraDeposit(createdExchange())));

    // when
    var actual = results.postingResult(SOME_EXCHANGE_ID, REFERENCE, PostingOutcome.POSTED);

    // then
    assertThat(actual).isTrue();
    then(commandHandler).shouldHaveNoInteractions();
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldSendAScreeningDecisionToTheWorkflowOfTheTransferItNames() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(opened()));
    var reference = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":SCREENING:1";

    // when
    var actual = results.screeningResult(SOME_EXCHANGE_ID, reference, ScreeningDecision.HOLD);

    // then
    assertThat(actual).isTrue();
    then(signals).should().screeningResult(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference, ScreeningDecision.HOLD);
    assertThat(results.screeningResult(SOME_EXCHANGE_ID, SOME_EXCHANGE_ID + ":DEPOSIT_SCREENING_TRIGGERED",
      ScreeningDecision.HOLD)).isFalse();
  }

  @Test
  void shouldLeaveAnyOtherReferenceToTheExchangesWorkflow() {
    // when
    var actual = results.transferResult(SOME_EXCHANGE_ID, SOME_EXCHANGE_ID + ":SWEEP_TRIGGERED",
      new TransferResult(TransferOutcome.COMPLETED, "0xsweep", null));

    // then
    assertThat(actual).isFalse();
    then(exchanges).shouldHaveNoInteractions();
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDropAResultForNoRecordOfTheExchange() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

    // when
    var actual = results.transferResult(SOME_EXCHANGE_ID, REFERENCE,
      new TransferResult(TransferOutcome.COMPLETED, "0xreturn", null));

    // then
    assertThat(actual).isTrue();
    then(signals).shouldHaveNoInteractions();
  }
}

package com.cryptoswap.exchange.domain.unassigneddeposit;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.DEPOSIT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FAILURE_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_PAID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFailed;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import com.cryptoswap.exchange.domain.writeoff.WriteOffCommandHandler;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositReturnSettledHandlerTest {

  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);
  private static final String REFERENCE = KEY + ":RETURN_TRIGGERED:1";

  @Mock
  private UnassignedDepositRepository deposits;
  @Mock
  private EventPublisher<StateChangedEvent> publisher;
  @Mock
  private WriteOffCommandHandler writeOffs;

  private UnassignedDepositReturnSettledHandler handler;

  @BeforeEach
  void setUp() {
    handler = new UnassignedDepositReturnSettledHandler(deposits, new UnassignedDepositStateUpdater(), publisher,
      writeOffs, SOME_DEPOSIT_CLOCK);
  }

  @Test
  void shouldCompleteTheReturnAndRequestItsPosting() {
    // given
    var deposit = returnTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));
    var completed = deposit.returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit();
    var triggered = completed.returnPostingTriggered(SOME_DEPOSIT_CLOCK);

    // when
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH, FEE_PAID, null));

    // then
    then(deposits).should().save(triggered.unassignedDeposit());
    then(publisher).should().publish(Objects.requireNonNull(triggered.event()));
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldWarnOfACompletedReturnWithNoFee(CapturedOutput output) {
    // given
    var deposit = returnTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH, null, null));

    // then
    assertThat(output.getAll()).containsPattern("WARN .*Unassigned deposit returned with no network fee reported, its "
      + "Posting records none publicId=" + deposit.publicId());
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldWarnOfACompletedReturnWithAZeroFee(CapturedOutput output) {
    // given
    var deposit = returnTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH,
      new CryptoAmount(java.math.BigDecimal.ZERO, Asset.BTC), null));

    // then
    assertThat(output.getAll()).containsPattern("WARN .*Unassigned deposit returned with no network fee reported, its "
      + "Posting records none publicId=" + deposit.publicId());
  }

  @Test
  void shouldFailTheReturnWithItsReason() {
    // given
    var deposit = returnTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, false, null, null, FAILURE_REASON));

    // then
    then(deposits).should().save(deposit.returnFailed(null, FAILURE_REASON, null, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit());
    then(publisher).should().publish(null);
  }

  @Test
  void shouldRecordOneWriteOffWhenTheReturnCompletesAfterTheDrop() {
    // given
    var triggered = returnTriggered();
    var deposit = new UnassignedDepositStateUpdater().apply(triggered, triggered.dropSteps(SOME_DEPOSIT_CLOCK))
      .getLast().unassignedDeposit();
    var expected = deposit.returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit()
      .returnPostingTriggered(SOME_DEPOSIT_CLOCK).unassignedDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit), Optional.of(expected));
    var writeOff = new RecordWriteOff(KEY + ":DROPPED", null, UNASSIGNED_ADDRESS, DEPOSIT_AMOUNT,
      LedgerAccount.CUSTODY, UnassignedDeposit.DROPPED_AFTER_RETURN);
    given(writeOffs.record(writeOff)).willReturn(WriteOff.createNew(writeOff, SOME_DEPOSIT_CLOCK).writeOff());
    var settled = new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH, FEE_PAID, null);

    // when
    handler.handle(settled);
    handler.handle(settled);

    // then
    then(deposits).should(times(1)).save(expected);
    then(writeOffs).should(times(1)).record(writeOff);
  }

  @Test
  void shouldRecordNoWriteOffForAReturnCompletedWithNoDrop() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(returnTriggered()));

    // when
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH, FEE_PAID, null));

    // then
    then(writeOffs).shouldHaveNoInteractions();
  }

  @Test
  void shouldReverseADepositDroppedWhileItsReturnWasInFlightOnceTheReturnFails() {
    // given
    var triggered = returnTriggered();
    var deposit = new UnassignedDepositStateUpdater().apply(triggered, triggered.dropSteps(SOME_DEPOSIT_CLOCK))
      .getLast().unassignedDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));
    var expected = new UnassignedDepositStateUpdater().apply(deposit,
      deposit.returnFailedSteps(null, FAILURE_REASON, null, SOME_DEPOSIT_CLOCK)).getLast().unassignedDeposit();

    // when
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, false, null, null, FAILURE_REASON));

    // then
    then(deposits).should().save(expected);
    then(writeOffs).shouldHaveNoInteractions();
    then(publisher).should().publish(new UnassignedDepositPostingRequested(deposit.publicId(), UNASSIGNED_ADDRESS,
      KEY + ":DEPOSIT_DROPPED", UnassignedDeposit.DEPOSIT_DROPPED, List.of(
        new PostingEntry(LedgerAccount.OWED_TO_UNKNOWN_SENDERS, EntrySide.DEBIT, DEPOSIT_AMOUNT),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, DEPOSIT_AMOUNT))));
  }

  @Test
  void shouldRequestTheFeePostingOfAFailedReturnThatPaidAFee() {
    // given
    var deposit = returnTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, false, RETURN_HASH, FEE_PAID, FAILURE_REASON));

    // then
    then(deposits).should().save(new UnassignedDepositStateUpdater().apply(deposit, deposit.returnFailedSteps(
      RETURN_HASH, FAILURE_REASON, FEE_PAID, SOME_DEPOSIT_CLOCK)).getLast().unassignedDeposit());
    then(publisher).should().publish(new UnassignedDepositPostingRequested(deposit.publicId(), UNASSIGNED_ADDRESS,
      KEY + ":RETURN_FEE_POSTING_TRIGGERED:1", UnassignedDeposit.DEPOSIT_RETURN_FAILED, List.of(
        new PostingEntry(LedgerAccount.NETWORK_FEES, EntrySide.DEBIT, FEE_PAID),
        new PostingEntry(LedgerAccount.CUSTODY, EntrySide.CREDIT, FEE_PAID))));
  }

  @Test
  void shouldIgnoreAResultTheDepositNoLongerWaitsOn() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(returnCompleted()), Optional.of(returnFailed()));

    // when
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH, FEE_PAID, null));
    handler.handle(new UnassignedDepositReturnSettled(REFERENCE, false, null, null, FAILURE_REASON));

    // then
    then(deposits).should(org.mockito.Mockito.times(2)).findByKey(KEY);
    then(deposits).shouldHaveNoMoreInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAReferenceNoDepositHas() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.empty());
    var settled = new UnassignedDepositReturnSettled(REFERENCE, true, RETURN_HASH, FEE_PAID, null);

    // when / then
    assertThatThrownBy(() -> handler.handle(settled))
      .isInstanceOf(UnassignedDepositNotFoundException.class)
      .hasMessage("No unassigned deposit has the reference " + REFERENCE);
  }
}

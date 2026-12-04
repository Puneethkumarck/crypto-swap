package com.cryptoswap.exchange.domain.unassigneddeposit;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.droppedDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.unassignedSeenDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositDropped;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositDroppedHandlerTest {

  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);
  private static final UnassignedDepositDropped DROPPED = new UnassignedDepositDropped(UNASSIGNED_ADDRESS,
    unassignedSeenDeposit(0));

  @Mock
  private UnassignedDepositRepository deposits;

  private UnassignedDepositDroppedHandler handler;

  @BeforeEach
  void setUp() {
    handler = new UnassignedDepositDroppedHandler(deposits, REQUIRED_CONFIRMATIONS, new UnassignedDepositStateUpdater(),
      SOME_DEPOSIT_CLOCK);
  }

  @Test
  void shouldDropADepositStillConfirming() {
    // given
    var deposit = confirmingDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(deposit.dropped(SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  @Test
  void shouldKeepADepositDroppedBeforeItWasNotified() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.empty());
    var expected = UnassignedDeposit.createNew(UNASSIGNED_ADDRESS, unassignedSeenDeposit(0), 2, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit().dropped(SOME_DEPOSIT_CLOCK).unassignedDeposit();

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"));
  }

  @Test
  void shouldChangeNothingForADepositAlreadyDropped() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(droppedDeposit()));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).shouldHaveNoMoreInteractions();
  }

  // The coins may no longer be in custody: the deposit keeps its Ledger record for an operator, and is never
  // returned (#44 review).
  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldKeepADropAfterTheConfirmationsSoTheDepositIsNotReturned(CapturedOutput output) {
    // given
    var deposit = depositPostingCompleted();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).should().save(deposit.droppedAfterConfirmations(SOME_DEPOSIT_CLOCK).unassignedDeposit());
    assertThat(deposit.droppedAfterConfirmations(SOME_DEPOSIT_CLOCK).unassignedDeposit().isReturnable()).isFalse();
    assertThat(output.getAll()).containsPattern("ERROR .*Unassigned deposit dropped after its confirmations, it "
      + "cannot be returned and waits for an operator publicId=" + deposit.publicId() + " transferId="
      + deposit.transferId() + " status=DEPOSIT_POSTING_COMPLETED");
  }

  @Test
  void shouldChangeNothingForADropAlreadyKept() {
    // given
    var deposit = depositPostingCompleted().droppedAfterConfirmations(SOME_DEPOSIT_CLOCK).unassignedDeposit();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(DROPPED);

    // then
    then(deposits).shouldHaveNoMoreInteractions();
  }

}

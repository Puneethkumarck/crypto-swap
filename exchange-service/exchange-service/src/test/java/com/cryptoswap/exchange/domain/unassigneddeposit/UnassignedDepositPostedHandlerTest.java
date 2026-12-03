package com.cryptoswap.exchange.domain.unassigneddeposit;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPosted;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositPostedHandlerTest {

  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);
  private static final String DEPOSIT_REFERENCE = KEY + ":DEPOSIT_POSTING_TRIGGERED";
  private static final String RETURN_REFERENCE = KEY + ":RETURN_POSTING_TRIGGERED:1";

  @Mock
  private UnassignedDepositRepository deposits;

  private UnassignedDepositPostedHandler handler;

  @BeforeEach
  void setUp() {
    handler = new UnassignedDepositPostedHandler(deposits, SOME_DEPOSIT_CLOCK);
  }

  @Test
  void shouldCompleteTheDepositsPosting() {
    // given
    var deposit = depositPostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.POSTED));

    // then
    then(deposits).should().save(deposit.depositPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  @Test
  void shouldCompleteTheReturnsPosting() {
    // given
    var deposit = returnPostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, RETURN_REFERENCE, PostingOutcome.POSTED));

    // then
    then(deposits).should().save(deposit.returnPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit());
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldFailARefusedPostingAndAlertAnOperator(CapturedOutput output) {
    // given
    var deposit = depositPostingTriggered();
    given(deposits.findByKey(KEY)).willReturn(Optional.of(deposit));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.REFUSED));

    // then
    then(deposits).should().save(deposit.depositPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit());
    assertThat(output.getAll()).containsPattern("ERROR .*ledger-service refused an unassigned deposit's Posting, it "
      + "waits for an operator publicId=" + deposit.publicId() + " reference=" + DEPOSIT_REFERENCE);
  }

  @Test
  void shouldIgnoreAResultTheDepositNoLongerWaitsOn() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(depositPostingCompleted()));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.POSTED));

    // then
    then(deposits).shouldHaveNoMoreInteractions();
  }

  // A return's transfer reference is awaited in RETURN_TRIGGERED, but only by custody-service's result.
  @Test
  void shouldIgnoreAPostingResultNamingTheReturnsTransfer() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(returnTriggered()));

    // when
    handler.handle(new UnassignedDepositPosted(UNASSIGNED_ADDRESS, KEY + ":RETURN_TRIGGERED:1", PostingOutcome.POSTED));

    // then
    then(deposits).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRefuseAReferenceNoDepositHas() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.empty());
    var posted = new UnassignedDepositPosted(UNASSIGNED_ADDRESS, DEPOSIT_REFERENCE, PostingOutcome.POSTED);

    // when / then
    assertThatThrownBy(() -> handler.handle(posted))
      .isInstanceOf(UnassignedDepositNotFoundException.class)
      .hasMessage("No unassigned deposit has the reference " + DEPOSIT_REFERENCE);
  }

  @Test
  void shouldRefuseAResultForAnotherDepositAddress() {
    // given
    given(deposits.findByKey(KEY)).willReturn(Optional.of(depositPostingTriggered()));
    var posted = new UnassignedDepositPosted("bc1qanother", DEPOSIT_REFERENCE, PostingOutcome.POSTED);

    // when / then
    assertThatThrownBy(() -> handler.handle(posted)).isInstanceOf(UnassignedDepositNotFoundException.class);
  }
}

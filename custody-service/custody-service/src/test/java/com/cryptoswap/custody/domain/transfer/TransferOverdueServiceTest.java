package com.cryptoswap.custody.domain.transfer;

import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.acceptedTransfer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.custody.domain.transfer.model.core.ConfirmationDeadline;
import com.cryptoswap.custody.domain.transfer.model.core.OverdueAlertAttempts;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferOverdueServiceTest {

  private static final ConfirmationDeadline DEADLINE = new ConfirmationDeadline(Duration.ofHours(2));
  private static final OverdueAlertAttempts ATTEMPTS = new OverdueAlertAttempts(5);
  private static final Instant ACCEPTED_BEFORE = CONFIRMED_AT.minus(Duration.ofHours(2));

  @Mock
  private TransferRepository transfers;

  @Mock
  private TransferCommandHandler commandHandler;

  private TransferOverdueService service() {
    return new TransferOverdueService(transfers, commandHandler, DEADLINE, ATTEMPTS, CONFIRM_CLOCK);
  }

  @Test
  void shouldAlertEachSendAcceptedBeforeTheDeadline() {
    // given
    var overdue = List.of(acceptedTransfer(SWEEP_REQUEST), acceptedTransfer(SWEEP_REQUEST));
    given(transfers.findOverdue(ACCEPTED_BEFORE, 5, null, TransferOverdueService.PAGE_SIZE)).willReturn(overdue);
    given(commandHandler.alertOverdue(any())).willReturn(true);

    // when
    var alerted = service().alertOverdue();

    // then
    assertThat(alerted).isEqualTo(2);
    then(commandHandler).should().alertOverdue(overdue.get(0).publicId());
    then(commandHandler).should().alertOverdue(overdue.get(1).publicId());
  }

  // Each page starts after the last transfer of the one before, so each is tried once a run.
  @Test
  void shouldPageThroughAFullPageAfterItsLastTransfer() {
    // given
    var page = IntStream.range(0, TransferOverdueService.PAGE_SIZE).mapToObj(i -> acceptedTransfer(SWEEP_REQUEST))
      .toList();
    var last = List.of(acceptedTransfer(SWEEP_REQUEST));
    given(transfers.findOverdue(ACCEPTED_BEFORE, 5, null, TransferOverdueService.PAGE_SIZE)).willReturn(page);
    given(transfers.findOverdue(ACCEPTED_BEFORE, 5, page.getLast(), TransferOverdueService.PAGE_SIZE))
      .willReturn(last);
    given(commandHandler.alertOverdue(any())).willReturn(true);

    // when
    var alerted = service().alertOverdue();

    // then
    assertThat(alerted).isEqualTo(TransferOverdueService.PAGE_SIZE + 1);
  }

  // A transfer whose alert fails is counted and the run goes on; one settled meanwhile is not
  // counted as alerted.
  @Test
  void shouldCountAFailedAlertAndGoOnWithTheNextTransfer() {
    // given
    var failing = acceptedTransfer(SWEEP_REQUEST);
    var settledMeanwhile = acceptedTransfer(SWEEP_REQUEST);
    var next = acceptedTransfer(SWEEP_REQUEST);
    given(transfers.findOverdue(ACCEPTED_BEFORE, 5, null, TransferOverdueService.PAGE_SIZE))
      .willReturn(List.of(failing, settledMeanwhile, next));
    willThrow(new IllegalStateException("version changed")).given(commandHandler).alertOverdue(failing.publicId());
    given(commandHandler.alertOverdue(settledMeanwhile.publicId())).willReturn(false);
    given(commandHandler.alertOverdue(next.publicId())).willReturn(true);

    // when
    var alerted = service().alertOverdue();

    // then
    assertThat(alerted).isEqualTo(1);
    then(commandHandler).should().countFailedOverdueAlert(failing.publicId(), 5);
    then(commandHandler).should().alertOverdue(next.publicId());
  }

  @Test
  void shouldGoOnWhenAFailedAlertCannotBeCounted() {
    // given
    var failing = acceptedTransfer(SWEEP_REQUEST);
    var next = acceptedTransfer(SWEEP_REQUEST);
    given(transfers.findOverdue(ACCEPTED_BEFORE, 5, null, TransferOverdueService.PAGE_SIZE))
      .willReturn(List.of(failing, next));
    willThrow(new IllegalStateException("database down")).given(commandHandler).alertOverdue(failing.publicId());
    willThrow(new IllegalStateException("database down")).given(commandHandler)
      .countFailedOverdueAlert(failing.publicId(), 5);
    given(commandHandler.alertOverdue(next.publicId())).willReturn(true);

    // when
    var alerted = service().alertOverdue();

    // then
    assertThat(alerted).isEqualTo(1);
  }

  @Test
  void shouldAlertNothingWhenNoSendIsOverdue() {
    // given
    given(transfers.findOverdue(ACCEPTED_BEFORE, 5, null, TransferOverdueService.PAGE_SIZE))
      .willReturn(List.<Transfer>of());

    // when
    var alerted = service().alertOverdue();

    // then
    assertThat(alerted).isZero();
    then(commandHandler).shouldHaveNoInteractions();
  }
}

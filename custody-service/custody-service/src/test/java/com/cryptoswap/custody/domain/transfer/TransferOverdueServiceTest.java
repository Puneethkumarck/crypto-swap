package com.cryptoswap.custody.domain.transfer;

import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.acceptedTransfer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.domain.transfer.model.core.ConfirmationDeadline;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferOverdueServiceTest {

  private static final ConfirmationDeadline DEADLINE = new ConfirmationDeadline(Duration.ofHours(2));

  @Mock
  private TransferRepository transfers;

  @Mock
  private TransferCommandHandler commandHandler;

  private TransferOverdueService service() {
    return new TransferOverdueService(transfers, commandHandler, DEADLINE, CONFIRM_CLOCK);
  }

  @Test
  void shouldAlertEachSendAcceptedBeforeTheDeadline() {
    // given
    var overdue = List.of(acceptedTransfer(SWEEP_REQUEST), acceptedTransfer(SWEEP_REQUEST));
    given(transfers.findOverdue(CONFIRMED_AT.minus(Duration.ofHours(2)), TransferOverdueService.PAGE_SIZE))
      .willReturn(overdue);

    // when
    var alerted = service().alertOverdue();

    // then
    assertThat(alerted).isEqualTo(2);
    then(commandHandler).should().alertOverdue(overdue.get(0));
    then(commandHandler).should().alertOverdue(overdue.get(1));
  }

  @Test
  void shouldPageThroughAFullPage() {
    // given
    var page = Collections.nCopies(TransferOverdueService.PAGE_SIZE, acceptedTransfer(SWEEP_REQUEST));
    var last = List.of(acceptedTransfer(SWEEP_REQUEST));
    given(transfers.findOverdue(CONFIRMED_AT.minus(Duration.ofHours(2)), TransferOverdueService.PAGE_SIZE))
      .willReturn(page, last);

    // when
    var alerted = service().alertOverdue();

    // then
    assertThat(alerted).isEqualTo(TransferOverdueService.PAGE_SIZE + 1);
  }

  @Test
  void shouldAlertNothingWhenNoSendIsOverdue() {
    // given
    given(transfers.findOverdue(CONFIRMED_AT.minus(Duration.ofHours(2)), TransferOverdueService.PAGE_SIZE))
      .willReturn(List.<Transfer>of());

    // when
    var alerted = service().alertOverdue();

    // then
    assertThat(alerted).isZero();
    then(commandHandler).shouldHaveNoInteractions();
  }
}

package com.cryptoswap.venue.application.job;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.cryptoswap.venue.domain.withdrawal.WithdrawalConfirmationService;
import com.cryptoswap.venue.domain.withdrawal.WithdrawalConfirmationService.CheckOutcome;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WithdrawalConfirmationPollJobTest {

  private static final UUID FIRST = UUID.randomUUID();
  private static final UUID SECOND = UUID.randomUUID();

  @Mock
  private WithdrawalConfirmationService service;

  @InjectMocks
  private WithdrawalConfirmationPollJob job;

  @Test
  void shouldCheckEveryWithdrawalEvenWhenOneFails() {
    // given
    given(service.openWithdrawals()).willReturn(List.of(FIRST, SECOND));
    given(service.check(FIRST)).willThrow(new IllegalStateException("database gone"));
    given(service.check(SECOND)).willReturn(CheckOutcome.CHECKED);

    // when
    job.poll();

    // then
    then(service).should().check(SECOND);
  }

  @Test
  void shouldStopAtTheFirstWithdrawalTheVenueCannotAnswer() {
    // given
    given(service.openWithdrawals()).willReturn(List.of(FIRST, SECOND));
    given(service.check(FIRST)).willReturn(CheckOutcome.VENUE_DOWN);

    // when
    job.poll();

    // then
    then(service).should(never()).check(SECOND);
  }
}

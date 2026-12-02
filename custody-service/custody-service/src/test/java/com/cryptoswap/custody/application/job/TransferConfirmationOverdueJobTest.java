package com.cryptoswap.custody.application.job;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.domain.transfer.TransferOverdueService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferConfirmationOverdueJobTest {

  @Mock
  private TransferOverdueService transferOverdueService;

  @InjectMocks
  private TransferConfirmationOverdueJob job;

  @Test
  void shouldHandTheRunToTheDomain() {
    // given
    given(transferOverdueService.alertOverdue()).willReturn(1);

    // when
    job.alertOverdue();

    // then
    then(transferOverdueService).should().alertOverdue();
  }
}

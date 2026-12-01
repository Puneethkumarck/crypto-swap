package com.cryptoswap.venue.application.job;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.venue.domain.depositwatch.DepositCreditService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositCreditPollJobTest {

  @Mock
  private DepositCreditService service;

  @InjectMocks
  private DepositCreditPollJob job;

  @Test
  void shouldCheckEveryOpenWatchEvenWhenOneFails() {
    // given
    var first = UUID.randomUUID();
    var second = UUID.randomUUID();
    given(service.openWatches()).willReturn(List.of(first, second));
    willThrow(new IllegalStateException("database gone")).given(service).check(first);

    // when
    job.poll();

    // then
    then(service).should().check(first);
    then(service).should().check(second);
  }
}

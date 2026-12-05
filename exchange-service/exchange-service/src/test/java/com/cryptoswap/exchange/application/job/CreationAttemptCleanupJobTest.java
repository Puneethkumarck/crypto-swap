package com.cryptoswap.exchange.application.job;

import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.creationlimit.CreationLimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreationAttemptCleanupJobTest {

  @Mock
  private CreationLimiter creationLimiter;

  @InjectMocks
  private CreationAttemptCleanupJob job;

  @Test
  void shouldAskTheDomainToDeleteTheAttemptsPastTheWindow() {
    // when
    job.deleteAttemptsPastTheWindow();

    // then
    then(creationLimiter).should().deleteAttemptsPastTheWindow();
  }
}

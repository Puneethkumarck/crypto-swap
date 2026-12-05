package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ApprovalActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private ApprovalActivitiesImpl activities;

  @ParameterizedTest
  @EnumSource(ApprovalAnswer.class)
  void shouldGiveTheAnswerTheWaitClosedWith(ApprovalAnswer answer) {
    // given
    given(commandHandler.closeApproval(SOME_EXCHANGE_ID)).willReturn(answer);

    // when
    var actual = activities.closeApproval(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(answer);
  }
}

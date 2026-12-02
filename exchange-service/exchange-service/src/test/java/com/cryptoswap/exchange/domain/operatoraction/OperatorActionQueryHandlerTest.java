package com.cryptoswap.exchange.domain.operatoraction;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.BTC_ETH_ACTIONS_QUERY;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_OPERATOR_ACTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.operatoraction.model.OperatorActionPage;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OperatorActionQueryHandlerTest {

  @Mock
  private OperatorActionRepository actions;

  @InjectMocks
  private OperatorActionQueryHandler handler;

  @Test
  void shouldReturnThePageTheRepositoryFinds() {
    // given
    var page = new OperatorActionPage(List.of(SOME_OPERATOR_ACTION), 0, 20, 1);
    given(actions.find(BTC_ETH_ACTIONS_QUERY)).willReturn(page);

    // when
    var actual = handler.list(BTC_ETH_ACTIONS_QUERY);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(page);
  }
}

package com.cryptoswap.exchange.domain.unassigneddeposit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositPage;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.query.ListUnassignedDepositsQuery;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UnassignedDepositQueryHandlerTest {

  @Mock
  private UnassignedDepositRepository deposits;

  @InjectMocks
  private UnassignedDepositQueryHandler handler;

  @Test
  void shouldListAPageOfTheDeposits() {
    // given
    var query = new ListUnassignedDepositsQuery(1, 5);
    var page = new UnassignedDepositPage(List.of(), 1, 5, 3);
    given(deposits.findAll(query)).willReturn(page);

    // when
    var actual = handler.list(query);

    // then
    assertThat(actual).isEqualTo(page);
  }
}

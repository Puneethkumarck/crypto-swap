package com.cryptoswap.custody.domain.depositaddress;

import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_CAPACITIES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddressPool;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositAddressPoolQueryHandlerTest {

  @Mock
  private DepositAddressRepository repository;

  @Test
  void shouldReportCapacityAndRemainingSize() {
    // given
    given(repository.countHeld(Asset.USDT_ERC20)).willReturn(1L);
    var handler = new DepositAddressPoolQueryHandler(repository, SOME_CAPACITIES);

    // when
    var actual = handler.poolOf(Asset.USDT_ERC20);

    // then
    assertThat(actual).isEqualTo(new DepositAddressPool(Asset.USDT_ERC20, 3, 2));
  }
}

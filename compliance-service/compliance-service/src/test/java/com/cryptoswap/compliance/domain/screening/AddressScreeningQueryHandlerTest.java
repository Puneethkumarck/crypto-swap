package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_ADDRESS_SCREENING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.compliance.domain.common.model.Asset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AddressScreeningQueryHandlerTest {

  @Mock
  private ComplianceRecordRepository complianceRecordRepository;

  @InjectMocks
  private AddressScreeningQueryHandler handler;

  @Test
  void shouldFindTheFirstSettledEntryOnRecord() {
    // given
    given(complianceRecordRepository.findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS))
      .willReturn(Optional.of(SOME_ADDRESS_SCREENING));

    // when
    var actual = handler.findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).contains(SOME_ADDRESS_SCREENING);
  }
}

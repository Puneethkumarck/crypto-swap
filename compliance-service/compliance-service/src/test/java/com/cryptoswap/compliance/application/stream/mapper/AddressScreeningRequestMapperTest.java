package com.cryptoswap.compliance.application.stream.mapper;

import static com.cryptoswap.compliance.api.model.AddressScreeningFixtures.SOME_ADDRESS_SCREENING_REFERENCE;
import static com.cryptoswap.compliance.api.model.AddressScreeningFixtures.SOME_ADDRESS_SCREENING_REQUEST;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreeningRequestedEvent;
import org.junit.jupiter.api.Test;

class AddressScreeningRequestMapperTest {

  private final AddressScreeningRequestMapper mapper = new AddressScreeningRequestMapperImpl();

  @Test
  void shouldMapTheContractToTheDomainRequest() {
    // given
    var expected = new AddressScreeningRequestedEvent(SOME_EXCHANGE_ID, SOME_ADDRESS_SCREENING_REFERENCE, Asset.USDT,
      SOME_ETH_ADDRESS);

    // when
    var actual = mapper.toDomain(SOME_ADDRESS_SCREENING_REQUEST);

    // then
    assertThat(actual).isEqualTo(expected);
  }
}

package com.cryptoswap.custody.application.stream.mapper;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.RELEASE_COMMAND;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.depositaddress.model.events.ReleaseDepositAddress;
import org.junit.jupiter.api.Test;

class DepositAddressCommandMapperTest {

  private final DepositAddressCommandMapper mapper = new DepositAddressCommandMapperImpl();

  @Test
  void shouldMapARelease() {
    // when
    var actual = mapper.toDomain(RELEASE_COMMAND);

    // then
    assertThat(actual).isEqualTo(new ReleaseDepositAddress(SOME_EXCHANGE_ID));
  }
}

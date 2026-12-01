package com.cryptoswap.venue.domain.funding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.funding.model.core.FundingAddress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FundingAddressServiceTest {

  private static final String ADDRESS = "0x1f9840a85d5af5bf1d1762f925bdaddc4201f984";

  @Mock
  private FundingAddressProvider venue;

  @InjectMocks
  private FundingAddressService service;

  @Test
  void shouldAskTheVenueEachTime() {
    // given
    given(venue.fundingAddress(Asset.ETH)).willReturn(new FundingAddress(Asset.ETH, ADDRESS));

    // when
    var actual = service.fundingAddress(Asset.ETH);

    // then
    assertThat(actual).isEqualTo(new FundingAddress(Asset.ETH, ADDRESS));
  }
}

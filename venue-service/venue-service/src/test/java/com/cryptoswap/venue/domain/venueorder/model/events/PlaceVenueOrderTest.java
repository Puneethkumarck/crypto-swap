package com.cryptoswap.venue.domain.venueorder.model.events;

import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.aPlaceVenueOrder;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.UnsupportedPairException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PlaceVenueOrderTest {

  @Test
  void shouldRefuseTheSameAssetOnBothSides() {
    // given
    var request = aPlaceVenueOrder().receiveAsset(Asset.ETH);

    // when / then
    assertThatThrownBy(request::build)
      .isInstanceOf(UnsupportedPairException.class)
      .hasMessage("A pair needs two different Assets, got ETH and ETH");
  }

  @Test
  void shouldRefuseAnAmountThatIsNotPositive() {
    // given
    var request = aPlaceVenueOrder().amount(new CryptoAmount(BigDecimal.ZERO, Asset.ETH));

    // when / then
    assertThatThrownBy(request::build)
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Venue Order sells a positive amount, got 0");
  }
}

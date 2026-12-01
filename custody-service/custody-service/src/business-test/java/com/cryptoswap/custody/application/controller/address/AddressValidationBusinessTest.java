package com.cryptoswap.custody.application.controller.address;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

class AddressValidationBusinessTest extends BusinessTest {

  @Autowired
  AddressValidationBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper) {
    super(port, context, objectMapper);
  }

  @Test
  void shouldSayWhetherEachAddressCanReceiveItsAssetAndWhyNot() {
    // given
    bitGo.stubVerifyAddress(ETH_COIN, SOME_ETH_ADDRESS, true);
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, false);

    // when
    var valid = custodyService.validateAddress(new ValidateAddressRequest(AssetCode.USDT_ERC20, SOME_ETH_ADDRESS));
    var wrongFormat = custodyService
      .validateAddress(new ValidateAddressRequest(AssetCode.ETH, SOME_BTC_LEGACY_ADDRESS));
    var notValid = custodyService.validateAddress(new ValidateAddressRequest(AssetCode.BTC, SOME_BTC_BECH32_ADDRESS));

    // then
    assertThat(List.of(valid, wrongFormat, notValid)).containsExactly(
      new AddressValidationResponse(AssetCode.USDT_ERC20, SOME_ETH_ADDRESS, true, null, null),
      new AddressValidationResponse(AssetCode.ETH, SOME_BTC_LEGACY_ADDRESS, false, AddressRefusalReason.WRONG_FORMAT,
        "This address does not have the Ethereum format: 0x followed by 40 hexadecimal characters."),
      new AddressValidationResponse(AssetCode.BTC, SOME_BTC_BECH32_ADDRESS, false,
        AddressRefusalReason.NOT_VALID_ON_NETWORK,
        "This address is not a valid Bitcoin address. Check it for a mistyped or missing character."));
    assertThat(List.of(bitGo.verifyAddressRequests(ETH_COIN), bitGo.verifyAddressRequests(BTC_COIN)))
      .containsExactly(1, 1);
  }
}

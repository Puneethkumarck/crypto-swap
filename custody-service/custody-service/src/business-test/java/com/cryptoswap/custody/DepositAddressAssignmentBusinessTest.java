package com.cryptoswap.custody;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_SCRIPT_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.client.CustodyServiceUnavailableException;
import feign.FeignException;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;

class DepositAddressAssignmentBusinessTest extends BusinessTest {

  private static final String ERROR_DOCS = "https://docs.crypto-swap.invalid/errors/";
  private static final AssignDepositAddressRequest BTC = new AssignDepositAddressRequest(AssetCode.BTC);

  @Autowired
  DepositAddressAssignmentBusinessTest(@LocalServerPort int port, ApplicationContext context,
    ObjectMapper objectMapper) {
    super(port, context, objectMapper);
  }

  @Test
  void shouldAssignFromTheBoundedPoolUntilItIsEmpty() {
    // given
    bitGo.stubCreateAddresses(BTC_ADDRESS_CALL,
      List.of(SOME_BTC_LEGACY_ADDRESS, SOME_BTC_BECH32_ADDRESS, SOME_BTC_SCRIPT_ADDRESS));
    var first = UUID.randomUUID();
    var second = UUID.randomUUID();
    var initialPool = custodyService.depositAddressPool(AssetCode.BTC);

    // when
    var firstAddress = custodyService.assignDepositAddress(first, BTC);
    var replayedAddress = custodyService.assignDepositAddress(first, BTC);
    var secondAddress = custodyService.assignDepositAddress(second, BTC);
    var refusal = catchThrowableOfType(FeignException.Conflict.class,
      () -> custodyService.assignDepositAddress(UUID.randomUUID(), BTC));
    var emptyPool = custodyService.depositAddressPool(AssetCode.BTC);

    // then
    assertThat(List.of(firstAddress, replayedAddress, secondAddress)).containsExactly(
      new DepositAddressResponse(first, AssetCode.BTC, SOME_BTC_LEGACY_ADDRESS),
      new DepositAddressResponse(first, AssetCode.BTC, SOME_BTC_LEGACY_ADDRESS),
      new DepositAddressResponse(second, AssetCode.BTC, SOME_BTC_BECH32_ADDRESS));
    assertThat(List.of(initialPool, emptyPool)).containsExactly(
      new DepositAddressPoolResponse(AssetCode.BTC, 2, 2),
      new DepositAddressPoolResponse(AssetCode.BTC, 2, 0));
    assertThat(apiErrorOf(refusal)).isEqualTo(new ApiError("CSW-CUS-0002", "Conflict",
      "The BTC Deposit Address pool is empty", new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0002", Map.of())));
    assertThat(bitGo.createAddressRequests(BTC_ADDRESS_CALL)).isEqualTo(2);
  }

  @Test
  void shouldRefuseAnExchangeIdReusedForAnotherAsset() {
    // given
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);
    var exchangeId = UUID.randomUUID();
    custodyService.assignDepositAddress(exchangeId, new AssignDepositAddressRequest(AssetCode.USDC_ERC20));

    // when
    var refusal = catchThrowableOfType(FeignException.UnprocessableEntity.class,
      () -> custodyService.assignDepositAddress(exchangeId, BTC));

    // then
    assertThat(apiErrorOf(refusal)).isEqualTo(new ApiError("CSW-CUS-0003", "Unprocessable Content",
      "Exchange %s already holds a Deposit Address for USDC_ERC20; it cannot be given one for BTC"
        .formatted(exchangeId),
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0003", Map.of())));
    assertThat(bitGo.createAddressRequests(BTC_ADDRESS_CALL)).isZero();
    assertThat(custodyService.depositAddressPool(AssetCode.USDC_ERC20))
      .isEqualTo(new DepositAddressPoolResponse(AssetCode.USDC_ERC20, 3, 2));
  }

  // ADR-0019: the client turns custody-service's 503 into an exception the caller may retry, and
  // the slot reserved for the failed call goes back to the pool.
  @Test
  void shouldTellTheCallerToRetryWhenTheVendorIsUnavailable() {
    // given
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, HttpStatus.SERVICE_UNAVAILABLE);
    var before = custodyService.depositAddressPool(AssetCode.USDT_ERC20);

    // when
    var refusal = catchThrowableOfType(CustodyServiceUnavailableException.class,
      () -> custodyService.assignDepositAddress(UUID.randomUUID(),
        new AssignDepositAddressRequest(AssetCode.USDT_ERC20)));

    // then
    assertThat(apiErrorOf((FeignException) refusal.getCause())).isEqualTo(new ApiError("CSW-CUS-0006",
      "Service Unavailable", "A service custody-service depends on is unavailable; try again later",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of())));
    assertThat(custodyService.depositAddressPool(AssetCode.USDT_ERC20)).isEqualTo(before);
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL)).isEqualTo(1);
  }
}

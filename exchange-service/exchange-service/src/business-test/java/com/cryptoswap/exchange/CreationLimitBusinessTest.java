package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangeResponse;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import tools.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;

// A Guest creates Exchanges through exchange-service-client, with the address the ingress gives in X-Client-IP
// (#46, ADR-0027). The test profile allows 3 attempts an hour and 2 Exchanges waiting for a deposit per address.
class CreationLimitBusinessTest extends BusinessTest {

  @Autowired
  CreationLimitBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper) {
    super(port, objectMapper);
  }

  // What a refused call carries.
  private record Refusal(int httpStatus, Optional<ApiError> error) {

    static Refusal of(ExchangeServiceException exception) {
      return new Refusal(exception.httpStatus(), exception.error());
    }
  }

  @Test
  void shouldRefuseAThirdExchangeWaitingForADepositFromOneAddress() {
    // given
    givenEveryCheckPasses();
    var address = uniqueClientIp();
    exchangeServiceClient.createExchange(UUID.randomUUID().toString(), address, CREATE_EXCHANGE_REQUEST);
    exchangeServiceClient.createExchange(UUID.randomUUID().toString(), address, CREATE_EXCHANGE_REQUEST);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(UUID.randomUUID().toString(), address, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(409, Optional.of(apiError(HttpStatus.CONFLICT,
      ErrorCodes.TOO_MANY_OPEN_EXCHANGES, "Too many Exchanges started from your connection are waiting for a "
        + "deposit; send a deposit to one of them or wait for them to expire"))));
  }

  @Test
  void shouldRefuseTheFourthAttemptFromOneAddressWithinTheWindow() {
    // given: the third attempt is already refused by the cap, and still counts
    givenEveryCheckPasses();
    var address = uniqueClientIp();
    for (var attempt = 0; attempt < 3; attempt++) {
      attempt(address);
    }

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(UUID.randomUUID().toString(), address, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(409, Optional.of(apiError(HttpStatus.CONFLICT,
      ErrorCodes.CREATION_RATE_LIMITED, "Too many Exchanges were started from your connection recently; try again "
        + "later"))));
  }

  @Test
  void shouldCreateFromAnotherAddressWhileOneIsLimited() {
    // given
    givenEveryCheckPasses();
    var limited = uniqueClientIp();
    for (var attempt = 0; attempt < 4; attempt++) {
      attempt(limited);
    }

    // when
    var actual = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(actual).isEqualTo(exchangeResponse(actual.exchangeId(), actual.depositDeadline()));
  }

  @Test
  void shouldRefuseWhenNoDepositAddressIsFree() {
    // given
    givenEveryCheckPasses();
    custodyService.stubPoolEmptyForAnyExchange(AssetCode.BTC);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
        CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(409, Optional.of(apiError(HttpStatus.CONFLICT,
      ErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY, "No Deposit Address for BTC is free right now; try again later"))));
  }

  // One creation from the address, whether it is admitted or refused.
  private void attempt(String address) {
    try {
      exchangeServiceClient.createExchange(UUID.randomUUID().toString(), address, CREATE_EXCHANGE_REQUEST);
    } catch (ExchangeServiceException refused) {
      assertThat(refused.httpStatus()).isEqualTo(409);
    }
  }
}

package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangeResponse;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

// A Guest creates Exchanges through exchange-service-client, with the address the ingress gives in X-Client-IP
// (#46, ADR-0027). The test profile allows 3 attempts an hour and 2 Exchanges waiting for a deposit per address.
class CreationLimitBusinessTest extends BusinessTest {

  private final ObjectMapper objectMapper;
  private final HttpClient http = HttpClient.newHttpClient();

  @Autowired
  CreationLimitBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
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

  // exchange-service-client always sends the header, so the request is made as a caller that forgot it would make it.
  @Test
  void shouldRefuseACreationWithoutTheClientAddress() throws Exception {
    // given
    givenEveryCheckPasses();

    // when
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + GuestRoutes.EXCHANGES))
      .header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString())
      .header("X-Forwarded-For", uniqueClientIp())
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(CREATE_EXCHANGE_REQUEST)))
      .build(), HttpResponse.BodyHandlers.ofString());

    // then
    assertThat(new Refusal(response.statusCode(), Optional.of(objectMapper.readValue(response.body(), ApiError.class))))
      .isEqualTo(new Refusal(400, Optional.of(apiError(HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'X-Client-IP' is not present."))));
    assertThat(venueService.quoteQueries()).isZero();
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

  // The first try finds the pool empty; by the retry, with the same Idempotency-Key and payload, an address is free.
  @Test
  void shouldCreateTheExchangeWhenARetryFindsADepositAddressFree() {
    // given
    givenEveryCheckPasses();
    custodyService.stubPoolEmptyForAnyExchangeOnTheFirstTry(AssetCode.BTC, SOME_DEPOSIT_ADDRESS);
    var key = UUID.randomUUID().toString();
    var address = uniqueClientIp();
    var firstTry = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(key, address, CREATE_EXCHANGE_REQUEST));

    // when
    var actual = exchangeServiceClient.createExchange(key, address, CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(Refusal.of(firstTry)).isEqualTo(new Refusal(409, Optional.of(apiError(HttpStatus.CONFLICT,
      ErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY, "No Deposit Address for BTC is free right now; try again later"))));
    assertThat(actual).isEqualTo(exchangeResponse(actual.exchangeId(), actual.depositDeadline()));
    assertThat(custodyService.assignedExchangeIds()).containsExactly(actual.exchangeId(), actual.exchangeId());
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

package com.cryptoswap.ledger.application.controller.balance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.AccountBalanceResponse;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.application.controller.ErrorCodes;
import com.cryptoswap.ledger.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

class InternalBalanceControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String PATH = "/internal/v1/balances";

  @Autowired
  InternalBalanceControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
  }

  @Test
  void shouldAnswerEveryAccountInEveryAsset() throws Exception {
    // when
    var result = mockMvc.perform(get(PATH)).andReturn();

    // then
    var actual = List.of(responseReader.read(result, AccountBalanceResponse[].class));
    assertThat(actual).hasSize(32);
    assertThat(actual).extracting(AccountBalanceResponse::account).startsWith(Account.CUSTODY, Account.CUSTODY,
      Account.CUSTODY, Account.CUSTODY, Account.VENUE).endsWith(Account.OWED_TO_UNKNOWN_SENDERS);
  }

  @Test
  void shouldAnswerOneAccountInOneAssetWithTheAssetsDecimals() throws Exception {
    // when
    var result = mockMvc.perform(get(PATH).param("account", "HOLDING_WALLET").param("asset", "USDT")).andReturn();

    // then
    assertThat(result.getResponse().getContentAsString())
      .isEqualTo("[{\"account\":\"HOLDING_WALLET\",\"asset\":\"USDT\",\"balance\":0.000000}]");
    assertThat(List.of(responseReader.read(result, AccountBalanceResponse[].class))).containsExactly(
      new AccountBalanceResponse(Account.HOLDING_WALLET, Asset.USDT, new BigDecimal("0.000000")));
  }

  @ParameterizedTest
  @CsvSource({"asset, DOGE", "account, TREASURY"})
  void shouldRefuseAnUnknownFilterValue(String parameter, String value) throws Exception {
    // when
    var result = mockMvc.perform(get(PATH).param(parameter, value)).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of(parameter, List.of("has an unsupported value")));
  }
}

package com.cryptoswap.exchange.infrastructure.client.custody;

import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.VALIDATE_RECIPIENT;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.custodyApiError;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.exchange.domain.exchange.AddressValidator;
import com.cryptoswap.exchange.domain.exchange.DepositAddressProvider;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.stubs.custody.DepositAddressAssignment;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

class CustodyServiceAddressAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final DepositAddressAssignment ASSIGN_BTC = DepositAddressAssignment.of(SOME_EXCHANGE_ID,
    AssetCode.BTC);

  private final AddressValidator addressValidator;
  private final DepositAddressProvider depositAddresses;

  @Autowired
  CustodyServiceAddressAdapterIntegrationTest(ObjectMapper objectMapper, AddressValidator addressValidator,
    DepositAddressProvider depositAddresses) {
    super(objectMapper);
    this.addressValidator = addressValidator;
    this.depositAddresses = depositAddresses;
  }

  @Nested
  class ValidationTests {

    @Test
    void shouldAnswerValidForAValidAddress() {
      // given
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, SOME_RECIPIENT_ADDRESS, true, null,
        null));

      // when
      var actual = addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS);

      // then
      assertThat(actual).isEqualTo(AddressVerdict.VALID);
    }

    @ParameterizedTest
    @CsvSource({"WRONG_FORMAT, WRONG_FORMAT", "NOT_VALID_ON_NETWORK, NOT_VALID_ON_NETWORK"})
    void shouldAnswerTheReasonOfAnInvalidAddress(AddressRefusalReason reason, AddressVerdict expected) {
      // given
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, SOME_RECIPIENT_ADDRESS, false,
        reason, "Not an address"));

      // when
      var actual = addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS);

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"USDT, USDT_ERC20", "USDC, USDC_ERC20", "BTC, BTC", "ETH, ETH"})
    void shouldNameEachAssetAsCustodyServiceDoes(Asset asset, AssetCode code) {
      // given
      custodyService.stubValidation(new AddressValidationResponse(code, SOME_RECIPIENT_ADDRESS, true, null, null));

      // when
      var actual = addressValidator.validate(asset, SOME_RECIPIENT_ADDRESS);

      // then
      assertThat(actual).isEqualTo(AddressVerdict.VALID);
    }

    @Test
    void shouldFailWhenAnInvalidAddressComesWithNoReason() {
      // given
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, SOME_RECIPIENT_ADDRESS, false, null,
        null));

      // when / then
      assertThatThrownBy(() -> addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS))
        .isInstanceOf(DependencyRefusedException.class)
        .hasMessage("custody-service gave an answer that cannot be used: an invalid address with no reason");
    }

    @Test
    void shouldBeUnavailableWhenTheCustodyVendorIs() {
      // given
      custodyService.stubValidationError(VALIDATE_RECIPIENT, 503,
        custodyApiError("CSW-CUS-0006", "Service Unavailable"));

      // when / then
      assertThatThrownBy(() -> addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS))
        .isInstanceOf(DependencyUnavailableException.class)
        .hasMessage("custody-service reports its vendor unavailable");
    }

    @Test
    void shouldBeUnavailableWhenCustodyServiceFails() {
      // given
      custodyService.stubValidationError(VALIDATE_RECIPIENT, 500,
        custodyApiError("CSW-CUS-0004", "Internal Server Error"));

      // when / then
      assertThatThrownBy(() -> addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS))
        .isInstanceOf(DependencyUnavailableException.class)
        .hasMessage("custody-service answered 500");
    }

    @Test
    void shouldBeUnavailableWhenTheConnectionBreaks() {
      // given
      custodyService.stubValidationFault(VALIDATE_RECIPIENT);

      // when / then
      assertThatThrownBy(() -> addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS))
        .isInstanceOf(DependencyUnavailableException.class)
        .hasMessage("custody-service gave no answer");
    }

    // Headers that came, then a body that broke off: Feign gives the failure the 200 status of the
    // headers, but custody-service gave no answer, as for a connection reset before them.
    @ParameterizedTest
    @EnumSource(value = Fault.class, names = {"MALFORMED_RESPONSE_CHUNK", "RANDOM_DATA_THEN_CLOSE"})
    void shouldBeUnavailableWhenTheAnswerBreaksOff(Fault fault) {
      // given
      custodyService.stubValidationFault(VALIDATE_RECIPIENT, fault);

      // when / then
      assertThatThrownBy(() -> addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS))
        .isInstanceOf(DependencyUnavailableException.class)
        .hasMessage("custody-service gave no answer");
    }

    @Test
    void shouldFailWhenCustodyServiceRefusesTheCall() {
      // given
      custodyService.stubValidationError(VALIDATE_RECIPIENT, 400, custodyApiError("CSW-CUS-0001", "Bad Request"));

      // when / then
      assertThatThrownBy(() -> addressValidator.validate(Asset.ETH, SOME_RECIPIENT_ADDRESS))
        .isInstanceOf(DependencyRefusedException.class)
        .hasMessage("custody-service refused the call with 400");
    }
  }

  @Nested
  class AssignmentTests {

    @Test
    void shouldAnswerTheAssignedDepositAddress() {
      // given
      custodyService.stubAssignment(new DepositAddressResponse(SOME_EXCHANGE_ID, AssetCode.BTC, SOME_DEPOSIT_ADDRESS));

      // when
      var actual = depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC);

      // then
      assertThat(actual).isEqualTo(SOME_DEPOSIT_ADDRESS);
    }

    @Test
    void shouldFailWhenTheAddressIsForAnotherExchange() {
      // given
      custodyService.stubAssignmentBody(ASSIGN_BTC, 200, objectMapper.writeValueAsString(new DepositAddressResponse(
        UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110"), AssetCode.BTC, SOME_DEPOSIT_ADDRESS)));

      // when / then
      assertThatThrownBy(() -> depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC))
        .isInstanceOf(DependencyRefusedException.class)
        .hasMessage("custody-service gave an answer that cannot be used: a Deposit Address for another Exchange "
          + "or Asset, or none");
    }

    @ParameterizedTest
    @EnumSource(value = AssetCode.class, names = {"ETH"})
    void shouldFailWhenTheAddressIsForAnotherAsset(AssetCode other) {
      // given
      custodyService.stubAssignmentBody(ASSIGN_BTC, 200, objectMapper.writeValueAsString(new DepositAddressResponse(
        SOME_EXCHANGE_ID, other, SOME_DEPOSIT_ADDRESS)));

      // when / then
      assertThatThrownBy(() -> depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC))
        .isInstanceOf(DependencyRefusedException.class);
    }

    @Test
    void shouldRefuseForAnEmptyPoolNamingTheAsset() {
      // given
      custodyService.stubAssignmentError(ASSIGN_BTC, 409, custodyApiError("CSW-CUS-0002", "Conflict"));

      // when / then
      assertThatThrownBy(() -> depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC))
        .isInstanceOf(DepositAddressPoolEmptyException.class)
        .hasMessage("No Deposit Address for BTC is free right now; try again later");
    }

    @ParameterizedTest
    @CsvSource({"409, CSW-CUS-0009", "422, CSW-CUS-0003", "409, CSW-CUS-0006"})
    void shouldFailForAnyOtherRefusalOfTheAssignment(int status, String code) {
      // given
      custodyService.stubAssignmentError(ASSIGN_BTC, status, custodyApiError(code, "Refused"));

      // when / then
      assertThatThrownBy(() -> depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC))
        .isInstanceOf(DependencyRefusedException.class)
        .hasMessage("custody-service refused the call with " + status);
    }

    @Test
    void shouldFailForAConflictWithNoReadableBody() {
      // given
      custodyService.stubAssignmentBody(ASSIGN_BTC, 409, "not json");

      // when / then
      assertThatThrownBy(() -> depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC))
        .isInstanceOf(DependencyRefusedException.class)
        .hasMessage("custody-service refused the call with 409");
    }

    @Test
    void shouldBeUnavailableWhenTheAnswerBreaksOff() {
      // given
      custodyService.stubAssignmentFault(ASSIGN_BTC, Fault.MALFORMED_RESPONSE_CHUNK);

      // when / then
      assertThatThrownBy(() -> depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC))
        .isInstanceOf(DependencyUnavailableException.class)
        .hasMessage("custody-service gave no answer");
    }

    @Test
    void shouldBeUnavailableWhenCustodyServiceIs() {
      // given
      custodyService.stubAssignmentError(ASSIGN_BTC, 503, custodyApiError("CSW-CUS-0006", "Service Unavailable"));

      // when / then
      assertThatThrownBy(() -> depositAddresses.assign(SOME_EXCHANGE_ID, Asset.BTC))
        .isInstanceOf(DependencyUnavailableException.class)
        .hasMessage("custody-service reports its vendor unavailable");
    }
  }
}

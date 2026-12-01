package com.cryptoswap.compliance.application.controller.record;

import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.depositScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.compliance.application.controller.ErrorCodes;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

class InternalComplianceRecordControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String PATH = "/internal/v1/compliance-records/";

  private final ComplianceRecordRepository complianceRecord;

  @Autowired
  InternalComplianceRecordControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    ComplianceRecordRepository complianceRecord) {
    super(objectMapper, mockMvc);
    this.complianceRecord = complianceRecord;
  }

  @Test
  void shouldAnswerWithBothKindsOfScreeningOldestFirst() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var address = complianceRecord.save(addressScreeningBuilder().exchangeId(exchangeId)
      .result(com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult.CLEAR)
      .decision(com.cryptoswap.compliance.domain.screening.model.core.Decision.PROCEED).build());
    var later = complianceRecord.saveDeposit(depositScreeningBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":2").screenedAt(SOME_SCREENED_AT.plusSeconds(60)).build());
    var earlier = complianceRecord.saveDeposit(depositScreeningBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":1").build());
    var expected = new ComplianceRecordResponse(exchangeId,
      List.of(new ComplianceRecordResponse.RecipientAddressScreening(Asset.USDT, address.address(),
        ScreeningResult.CLEAR, Decision.PROCEED, SOME_SCREENED_AT)),
      List.of(depositOf(earlier.reference(), earlier.transaction().depositAddress(), SOME_SCREENED_AT),
        depositOf(later.reference(), later.transaction().depositAddress(), SOME_SCREENED_AT.plusSeconds(60))));

    // when
    var result = mockMvc.perform(get(PATH + exchangeId)).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseReader.read(result, ComplianceRecordResponse.class)).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(expected);
  }

  @Test
  void shouldAnswerWithEmptyListsForAnExchangeWithNothingOnRecord() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = mockMvc.perform(get(PATH + exchangeId)).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseReader.read(result, ComplianceRecordResponse.class))
      .isEqualTo(new ComplianceRecordResponse(exchangeId, List.of(), List.of()));
  }

  @Test
  void shouldRefuseAPathThatIsNotAnExchangeId() throws Exception {
    // when
    var result = mockMvc.perform(get(PATH + "not-a-uuid")).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of("exchangeId", List.of("is not a valid value")));
  }

  private static ComplianceRecordResponse.DepositScreening depositOf(String reference, String depositAddress,
    java.time.Instant screenedAt) {
    return new ComplianceRecordResponse.DepositScreening(reference, Asset.USDT, depositAddress,
      com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_TRANSACTION_HASH, new BigDecimal("250.125"),
      ScreeningResult.FLAGGED, Decision.HOLD, screenedAt);
  }
}

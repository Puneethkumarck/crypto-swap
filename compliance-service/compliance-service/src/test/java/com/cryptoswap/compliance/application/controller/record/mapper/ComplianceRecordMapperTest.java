package com.cryptoswap.compliance.application.controller.record.mapper;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_ADDRESS_SCREENING;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.query.ComplianceRecord;
import java.util.List;
import org.junit.jupiter.api.Test;

class ComplianceRecordMapperTest {

  private final ComplianceRecordMapper mapper = new ComplianceRecordMapperImpl();

  @Test
  void shouldMapBothKindsOfScreeningWithoutTheirIds() {
    // given
    var record = new ComplianceRecord(SOME_EXCHANGE_ID, List.of(SOME_ADDRESS_SCREENING),
      List.of(SOME_DEPOSIT_SCREENING));
    var deposit = SOME_DEPOSIT_SCREENING.transaction();
    var expected = new ComplianceRecordResponse(SOME_EXCHANGE_ID,
      List.of(new ComplianceRecordResponse.RecipientAddressScreening(Asset.USDT, SOME_ADDRESS_SCREENING.address(),
        ScreeningResult.FLAGGED, Decision.REFUSE, SOME_ADDRESS_SCREENING.screenedAt())),
      List.of(new ComplianceRecordResponse.DepositScreening(SOME_DEPOSIT_SCREENING.reference(), Asset.USDT,
        deposit.depositAddress(), deposit.transactionHash(), deposit.amount().value(), ScreeningResult.FLAGGED,
        Decision.HOLD, SOME_DEPOSIT_SCREENING.screenedAt())));

    // when
    var actual = mapper.toResponse(record);

    // then
    assertThat(actual).isEqualTo(expected);
  }
}

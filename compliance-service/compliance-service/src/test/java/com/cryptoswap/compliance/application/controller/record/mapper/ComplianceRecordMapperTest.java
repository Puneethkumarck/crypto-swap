package com.cryptoswap.compliance.application.controller.record.mapper;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_ADDRESS_SCREENING;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_KYC_DOCUMENT_LINK;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_REVIEW_DECISION;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ReviewOutcome;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.query.ComplianceRecord;
import java.util.List;
import org.junit.jupiter.api.Test;

class ComplianceRecordMapperTest {

  private final ComplianceRecordMapper mapper = new ComplianceRecordMapperImpl();

  @Test
  void shouldMapTheScreeningsAndTheReviewWithoutTheirIds() {
    // given
    var record = new ComplianceRecord(SOME_EXCHANGE_ID, List.of(SOME_ADDRESS_SCREENING),
      List.of(SOME_DEPOSIT_SCREENING), List.of(SOME_REVIEW_DECISION), List.of(SOME_KYC_DOCUMENT_LINK));
    var deposit = SOME_DEPOSIT_SCREENING.transaction();
    var expected = new ComplianceRecordResponse(SOME_EXCHANGE_ID,
      List.of(new ComplianceRecordResponse.RecipientAddressScreening(Asset.USDT, SOME_ADDRESS_SCREENING.address(),
        ScreeningResult.FLAGGED, Decision.REFUSE, SOME_ADDRESS_SCREENING.screenedAt(),
        SOME_ADDRESS_SCREENING.reference())),
      List.of(new ComplianceRecordResponse.DepositScreening(SOME_DEPOSIT_SCREENING.reference(), Asset.USDT,
        deposit.depositAddress(), deposit.transactionHash(), deposit.amount().value(), ScreeningResult.FLAGGED,
        Decision.HOLD, SOME_DEPOSIT_SCREENING.screenedAt())),
      List.of(new ComplianceRecordResponse.ReviewDecision(SOME_REVIEW_DECISION.idempotencyKey(), ReviewOutcome.RELEASE,
        SOME_REVIEW_DECISION.operator(), SOME_REVIEW_DECISION.decidedAt())),
      List.of(new ComplianceRecordResponse.KycDocument(SOME_KYC_DOCUMENT_LINK.idempotencyKey(),
        SOME_KYC_DOCUMENT_LINK.documentReference(), SOME_KYC_DOCUMENT_LINK.operator(),
        SOME_KYC_DOCUMENT_LINK.linkedAt())));

    // when
    var actual = mapper.toResponse(record);

    // then
    assertThat(actual).isEqualTo(expected);
  }
}

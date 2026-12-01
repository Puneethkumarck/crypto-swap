package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_REFERENCE;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_ADDRESS_SCREENING;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_KYC_DOCUMENT_LINK;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_REVIEW_DECISION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.compliance.domain.review.ReviewRecordRepository;
import com.cryptoswap.compliance.domain.screening.model.query.ComplianceRecord;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ComplianceRecordQueryHandlerTest {

  @Mock
  private ComplianceRecordRepository complianceRecordRepository;

  @Mock
  private ReviewRecordRepository reviewRecordRepository;

  @InjectMocks
  private ComplianceRecordQueryHandler handler;

  @Test
  void shouldReturnTheScreeningsAndTheReviewOfTheExchange() {
    // given
    given(complianceRecordRepository.findByExchangeId(SOME_EXCHANGE_ID)).willReturn(List.of(SOME_ADDRESS_SCREENING));
    given(complianceRecordRepository.findDepositsByExchangeId(SOME_EXCHANGE_ID))
      .willReturn(List.of(SOME_DEPOSIT_SCREENING));
    given(reviewRecordRepository.findDecisionsByExchangeId(SOME_EXCHANGE_ID)).willReturn(List.of(SOME_REVIEW_DECISION));
    given(reviewRecordRepository.findKycDocumentsByExchangeId(SOME_EXCHANGE_ID))
      .willReturn(List.of(SOME_KYC_DOCUMENT_LINK));

    // when
    var actual = handler.find(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(new ComplianceRecord(SOME_EXCHANGE_ID, List.of(SOME_ADDRESS_SCREENING),
      List.of(SOME_DEPOSIT_SCREENING), List.of(SOME_REVIEW_DECISION), List.of(SOME_KYC_DOCUMENT_LINK)));
  }

  @Test
  void shouldFindADepositScreeningByItsReference() {
    // given
    given(complianceRecordRepository.findDepositByReference(SOME_REFERENCE))
      .willReturn(Optional.of(SOME_DEPOSIT_SCREENING));

    // when
    var actual = handler.findDepositByReference(SOME_REFERENCE);

    // then
    assertThat(actual).contains(SOME_DEPOSIT_SCREENING);
  }
}

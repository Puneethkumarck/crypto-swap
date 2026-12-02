package com.cryptoswap.compliance.domain.review;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_KYC_DOCUMENT_LINK;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_REVIEW_DECISION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReviewQueryHandlerTest {

  @Mock
  private ReviewRecordRepository reviewRecordRepository;

  @InjectMocks
  private ReviewQueryHandler handler;

  @Test
  void shouldFindADecisionByItsExchangeAndKey() {
    // given
    given(reviewRecordRepository.findDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY))
      .willReturn(Optional.of(SOME_REVIEW_DECISION));

    // when
    var actual = handler.findDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY);

    // then
    assertThat(actual).contains(SOME_REVIEW_DECISION);
  }

  @Test
  void shouldFindALinkByItsExchangeAndKey() {
    // given
    given(reviewRecordRepository.findKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY))
      .willReturn(Optional.of(SOME_KYC_DOCUMENT_LINK));

    // when
    var actual = handler.findKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY);

    // then
    assertThat(actual).contains(SOME_KYC_DOCUMENT_LINK);
  }
}

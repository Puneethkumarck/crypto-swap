package com.cryptoswap.compliance.domain.review;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static com.cryptoswap.compliance.test.TestUtils.argThatIsEqualIgnoring;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.kycDocumentLinkBuilder;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.reviewDecisionBuilder;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// The handler stamps the entry from its clock, so what it saves is compared with the time; only the generated ids
// are left out.
@ExtendWith(MockitoExtension.class)
class ReviewCommandHandlerTest {

  // Nanoseconds the record cannot keep: the entry is stamped to the microsecond.
  private static final Instant NOW = Instant.parse("2026-12-01T09:30:00.123456789Z");
  private static final Instant RECORDED_AT = Instant.parse("2026-12-01T09:30:00.123456Z");

  @Mock
  private ReviewRecordRepository reviewRecordRepository;

  private ReviewCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new ReviewCommandHandler(reviewRecordRepository, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldSaveTheDecisionAtTheMicrosecondOfTheClock() {
    // given
    var expected = reviewDecisionBuilder().outcome(ReviewOutcome.REFUND).decidedAt(RECORDED_AT).build();

    // when
    handler.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.REFUND, SOME_OPERATOR);

    // then
    then(reviewRecordRepository).should().saveDecision(argThatIsEqualIgnoring(expected, "id", "publicId"));
  }

  @Test
  void shouldSaveTheLinkAtTheMicrosecondOfTheClock() {
    // given
    var expected = kycDocumentLinkBuilder().linkedAt(RECORDED_AT).build();

    // when
    handler.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE, SOME_OPERATOR);

    // then
    then(reviewRecordRepository).should().saveKycDocument(argThatIsEqualIgnoring(expected, "id", "publicId"));
  }
}

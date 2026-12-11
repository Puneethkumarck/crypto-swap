package com.cryptoswap.compliance.infrastructure.db.review;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_RECORDED_AT;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.kycDocumentLinkBuilder;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.reviewDecisionBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.domain.exceptions.DuplicateIdempotencyKeyException;
import com.cryptoswap.compliance.domain.review.ReviewRecordRepository;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ReviewRecordRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final ReviewRecordRepository repository;

  @Autowired
  ReviewRecordRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, ReviewRecordRepository repository) {
    super(objectMapper);
    this.repository = repository;
  }

  @Test
  void shouldReadBackTheSavedDecisionByItsExchangeAndKey() {
    // given
    var decision = repository.saveDecision(reviewDecisionBuilder().exchangeId(UUID.randomUUID()).build());

    // when
    var actual = repository.findDecision(decision.exchangeId(), SOME_IDEMPOTENCY_KEY);

    // then
    assertThat(actual).contains(decision);
  }

  @Test
  void shouldReadBackTheDepositReferenceOfASavedDecision() {
    // given
    var decision = repository.saveDecision(reviewDecisionBuilder().exchangeId(UUID.randomUUID())
      .outcome(ReviewOutcome.KEEP).depositReference("ref-" + UUID.randomUUID()).build());

    // when
    var actual = repository.findDecision(decision.exchangeId(), SOME_IDEMPOTENCY_KEY);

    // then
    assertThat(actual).contains(decision);
  }

  @Test
  void shouldFindADecisionByItsKeyExactly() {
    // given
    var exchangeId = UUID.randomUUID();
    repository.saveDecision(reviewDecisionBuilder().exchangeId(exchangeId).build());

    // when
    var otherCase = repository.findDecision(exchangeId, SOME_IDEMPOTENCY_KEY.toLowerCase(Locale.ROOT));

    // then
    assertThat(otherCase).isEmpty();
  }

  @Test
  void shouldRefuseASecondDecisionUnderTheSameExchangeAndKey() {
    // given
    var exchangeId = UUID.randomUUID();
    repository.saveDecision(reviewDecisionBuilder().exchangeId(exchangeId).build());
    var second = reviewDecisionBuilder().exchangeId(exchangeId).outcome(ReviewOutcome.REFUND).build();

    // when
    var thrown = catchThrowable(() -> repository.saveDecision(second));

    // then
    assertThat(thrown).isInstanceOf(DuplicateIdempotencyKeyException.class)
      .hasMessage("An entry is already on record for Exchange %s under idempotency key %s"
        .formatted(exchangeId, SOME_IDEMPOTENCY_KEY));
  }

  @Test
  void shouldAcceptTheSameKeyUnderAnotherExchange() {
    // given
    repository.saveDecision(reviewDecisionBuilder().exchangeId(UUID.randomUUID()).build());
    var other = reviewDecisionBuilder().exchangeId(UUID.randomUUID()).build();

    // when
    var saved = repository.saveDecision(other);

    // then
    assertThat(saved).isEqualTo(other);
  }

  @Test
  void shouldNotTakeAnotherIntegrityFailureForADuplicate() {
    // given
    var first = repository.saveDecision(reviewDecisionBuilder().exchangeId(UUID.randomUUID()).build());
    var samePublicId = new ReviewDecision(UUID.randomUUID(), first.publicId(), UUID.randomUUID(),
      SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, first.operator(), first.decidedAt(), null);

    // when
    var thrown = catchThrowable(() -> repository.saveDecision(samePublicId));

    // then
    assertThat(thrown).isInstanceOf(DataIntegrityViolationException.class)
      .isNotInstanceOf(DuplicateIdempotencyKeyException.class);
  }

  @Test
  void shouldListTheDecisionsOfAnExchangeOldestFirst() {
    // given
    var exchangeId = UUID.randomUUID();
    var later = repository.saveDecision(reviewDecisionBuilder().exchangeId(exchangeId).idempotencyKey("REVIEW-2")
      .decidedAt(SOME_RECORDED_AT.plusSeconds(30)).build());
    var earlier = repository.saveDecision(reviewDecisionBuilder().exchangeId(exchangeId).idempotencyKey("REVIEW-1")
      .build());
    repository.saveDecision(reviewDecisionBuilder().exchangeId(UUID.randomUUID()).build());

    // when
    var actual = repository.findDecisionsByExchangeId(exchangeId);

    // then
    assertThat(actual).isEqualTo(List.of(earlier, later));
  }

  @Test
  void shouldReadBackTheSavedLinkByItsExchangeAndKey() {
    // given
    var link = repository.saveKycDocument(kycDocumentLinkBuilder().exchangeId(UUID.randomUUID()).build());

    // when
    var actual = repository.findKycDocument(link.exchangeId(), SOME_IDEMPOTENCY_KEY);

    // then
    assertThat(actual).contains(link);
  }

  @Test
  void shouldRefuseASecondLinkUnderTheSameExchangeAndKey() {
    // given
    var exchangeId = UUID.randomUUID();
    repository.saveKycDocument(kycDocumentLinkBuilder().exchangeId(exchangeId).build());
    var second = kycDocumentLinkBuilder().exchangeId(exchangeId).documentReference("utility-bill.pdf").build();

    // when
    var thrown = catchThrowable(() -> repository.saveKycDocument(second));

    // then
    assertThat(thrown).isInstanceOf(DuplicateIdempotencyKeyException.class)
      .hasMessage("An entry is already on record for Exchange %s under idempotency key %s"
        .formatted(exchangeId, SOME_IDEMPOTENCY_KEY));
  }

  @Test
  void shouldListTheLinksOfAnExchangeOldestFirst() {
    // given
    var exchangeId = UUID.randomUUID();
    var later = repository.saveKycDocument(kycDocumentLinkBuilder().exchangeId(exchangeId).idempotencyKey("KYC-2")
      .linkedAt(SOME_RECORDED_AT.plusSeconds(30)).build());
    var earlier = repository.saveKycDocument(kycDocumentLinkBuilder().exchangeId(exchangeId).idempotencyKey("KYC-1")
      .build());
    repository.saveKycDocument(kycDocumentLinkBuilder().exchangeId(UUID.randomUUID()).build());

    // when
    var actual = repository.findKycDocumentsByExchangeId(exchangeId);

    // then
    assertThat(actual).isEqualTo(List.of(earlier, later));
  }
}

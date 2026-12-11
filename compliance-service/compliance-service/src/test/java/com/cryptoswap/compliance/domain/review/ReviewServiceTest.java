package com.cryptoswap.compliance.domain.review;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_KYC_DOCUMENT_LINK;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_REVIEW_DECISION;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.kycDocumentLinkBuilder;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.reviewDecisionBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.domain.exceptions.DuplicateIdempotencyKeyException;
import com.cryptoswap.compliance.domain.exceptions.IdempotencyException;
import com.cryptoswap.compliance.domain.review.model.core.RecordedEntry;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

  private static final String ANOTHER_DECISION = "Idempotency key %s of Exchange %s is on record for another review "
    + "decision";
  private static final String ANOTHER_LINK = "Idempotency key %s of Exchange %s is on record for another KYC document "
    + "link";

  @Mock
  private ReviewQueryHandler queryHandler;

  @Mock
  private ReviewCommandHandler commandHandler;

  @InjectMocks
  private ReviewService service;

  private static DuplicateIdempotencyKeyException duplicate() {
    return DuplicateIdempotencyKeyException.onRecord(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
      new IllegalStateException("duplicate key"));
  }

  @Nested
  class RecordDecision {

    @Test
    void shouldRecordADecisionWithNothingOnRecordUnderItsKey() {
      // given
      given(queryHandler.findDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY)).willReturn(Optional.empty());
      given(commandHandler.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
        SOME_OPERATOR)).willReturn(SOME_REVIEW_DECISION);

      // when
      var actual = service.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
        SOME_OPERATOR);

      // then
      assertThat(actual).isEqualTo(RecordedEntry.newlyRecorded(SOME_REVIEW_DECISION));
    }

    @Test
    void shouldReturnTheSameDecisionOnRecordWithoutRecordingAgain() {
      // given
      given(queryHandler.findDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY))
        .willReturn(Optional.of(SOME_REVIEW_DECISION));

      // when
      var actual = service.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
        SOME_OPERATOR);

      // then
      assertThat(actual).isEqualTo(RecordedEntry.onRecord(SOME_REVIEW_DECISION));
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAnotherDecisionUnderAKeyOnRecord() {
      // given
      given(queryHandler.findDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY))
        .willReturn(Optional.of(SOME_REVIEW_DECISION));

      // when
      var thrown = catchThrowable(() -> service.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
        ReviewOutcome.REFUND, null, SOME_OPERATOR));

      // then
      assertThat(thrown).isInstanceOf(IdempotencyException.class)
        .hasMessage(ANOTHER_DECISION.formatted(SOME_IDEMPOTENCY_KEY, SOME_EXCHANGE_ID));
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldReturnTheDecisionOfAConcurrentRequestThatWonTheKey() {
      // given
      var winner = reviewDecisionBuilder().build();
      given(queryHandler.findDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY)).willReturn(Optional.empty())
        .willReturn(Optional.of(winner));
      given(commandHandler.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
        SOME_OPERATOR)).willThrow(duplicate());

      // when
      var actual = service.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
        SOME_OPERATOR);

      // then
      assertThat(actual).isEqualTo(RecordedEntry.onRecord(winner));
    }

    @Test
    void shouldRefuseADecisionWhenAConcurrentRequestWonTheKeyWithAnother() {
      // given
      given(queryHandler.findDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY)).willReturn(Optional.empty())
        .willReturn(Optional.of(reviewDecisionBuilder().outcome(ReviewOutcome.REFUND).build()));
      given(commandHandler.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
        SOME_OPERATOR)).willThrow(duplicate());

      // when
      var thrown = catchThrowable(() -> service.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
        ReviewOutcome.RELEASE, null, SOME_OPERATOR));

      // then
      assertThat(thrown).isInstanceOf(IdempotencyException.class)
        .hasMessage(ANOTHER_DECISION.formatted(SOME_IDEMPOTENCY_KEY, SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRethrowTheDuplicateWhenTheWinnerCannotBeFound() {
      // given
      var duplicate = duplicate();
      given(queryHandler.findDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY)).willReturn(Optional.empty());
      given(commandHandler.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
        SOME_OPERATOR)).willThrow(duplicate);

      // when
      var thrown = catchThrowable(() -> service.recordDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
        ReviewOutcome.RELEASE, null, SOME_OPERATOR));

      // then
      assertThat(thrown).isSameAs(duplicate);
    }
  }

  @Nested
  class LinkKycDocument {

    @Test
    void shouldLinkADocumentWithNothingOnRecordUnderItsKey() {
      // given
      given(queryHandler.findKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY)).willReturn(Optional.empty());
      given(commandHandler.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
        SOME_OPERATOR)).willReturn(SOME_KYC_DOCUMENT_LINK);

      // when
      var actual = service.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
        SOME_OPERATOR);

      // then
      assertThat(actual).isEqualTo(RecordedEntry.newlyRecorded(SOME_KYC_DOCUMENT_LINK));
    }

    @Test
    void shouldReturnTheSameLinkOnRecordWithoutLinkingAgain() {
      // given
      given(queryHandler.findKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY))
        .willReturn(Optional.of(SOME_KYC_DOCUMENT_LINK));

      // when
      var actual = service.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
        SOME_OPERATOR);

      // then
      assertThat(actual).isEqualTo(RecordedEntry.onRecord(SOME_KYC_DOCUMENT_LINK));
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAnotherDocumentUnderAKeyOnRecord() {
      // given
      given(queryHandler.findKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY))
        .willReturn(Optional.of(SOME_KYC_DOCUMENT_LINK));

      // when
      var thrown = catchThrowable(() -> service.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
        "support-mail/2026-12-01/utility-bill.pdf", SOME_OPERATOR));

      // then
      assertThat(thrown).isInstanceOf(IdempotencyException.class)
        .hasMessage(ANOTHER_LINK.formatted(SOME_IDEMPOTENCY_KEY, SOME_EXCHANGE_ID));
      then(commandHandler).shouldHaveNoInteractions();
    }

    @Test
    void shouldReturnTheLinkOfAConcurrentRequestThatWonTheKey() {
      // given
      var winner = kycDocumentLinkBuilder().build();
      given(queryHandler.findKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY)).willReturn(Optional.empty())
        .willReturn(Optional.of(winner));
      given(commandHandler.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
        SOME_OPERATOR)).willThrow(duplicate());

      // when
      var actual = service.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
        SOME_OPERATOR);

      // then
      assertThat(actual).isEqualTo(RecordedEntry.onRecord(winner));
    }

    @Test
    void shouldRefuseALinkWhenAConcurrentRequestWonTheKeyWithAnother() {
      // given
      given(queryHandler.findKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY)).willReturn(Optional.empty())
        .willReturn(Optional.of(kycDocumentLinkBuilder().operator("ops-bob").build()));
      given(commandHandler.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
        SOME_OPERATOR)).willThrow(duplicate());

      // when
      var thrown = catchThrowable(() -> service.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
        SOME_DOCUMENT_REFERENCE, SOME_OPERATOR));

      // then
      assertThat(thrown).isInstanceOf(IdempotencyException.class)
        .hasMessage(ANOTHER_LINK.formatted(SOME_IDEMPOTENCY_KEY, SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRethrowTheDuplicateWhenTheWinnerCannotBeFound() {
      // given
      var duplicate = duplicate();
      given(queryHandler.findKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY)).willReturn(Optional.empty());
      given(commandHandler.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
        SOME_OPERATOR)).willThrow(duplicate);

      // when
      var thrown = catchThrowable(() -> service.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
        SOME_DOCUMENT_REFERENCE, SOME_OPERATOR));

      // then
      assertThat(thrown).isSameAs(duplicate);
    }
  }
}

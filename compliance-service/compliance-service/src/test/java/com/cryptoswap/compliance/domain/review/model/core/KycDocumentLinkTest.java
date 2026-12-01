package com.cryptoswap.compliance.domain.review.model.core;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_KYC_DOCUMENT_LINK;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_RECORDED_AT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class KycDocumentLinkTest {

  private record Identity(int idVersion, int publicIdVersion, boolean idsDistinct) {
  }

  @Test
  void shouldRecordWhatTheOperatorLinked() {
    // given
    var expected = new KycDocumentLink(UUID.randomUUID(), UUID.randomUUID(), SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
      SOME_DOCUMENT_REFERENCE, SOME_OPERATOR, SOME_RECORDED_AT);

    // when
    var actual = KycDocumentLink.createNew(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
      SOME_OPERATOR, SOME_RECORDED_AT);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @Test
  void shouldGiveEachNewLinkTimeBasedIdsOfItsOwn() {
    // given
    var first = KycDocumentLink.createNew(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
      SOME_OPERATOR, SOME_RECORDED_AT);

    // when
    var second = KycDocumentLink.createNew(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
      SOME_OPERATOR, SOME_RECORDED_AT);

    // then
    assertThat(new Identity(second.id().version(), second.publicId().version(),
      Stream.of(first.id(), first.publicId(), second.id(), second.publicId()).distinct().count() == 4))
      .isEqualTo(new Identity(1, 1, true));
  }

  @ParameterizedTest
  @CsvSource({
    "support-mail/2026-12-01/passport.pdf, ops-alice, true",
    "support-mail/2026-12-01/utility-bill.pdf, ops-alice, false",
    "support-mail/2026-12-01/passport.pdf, ops-bob, false",
    "support-mail/2026-12-01/PASSPORT.pdf, ops-alice, false"})
  void shouldBeTheSameLinkOnlyForTheSameDocumentAndOperator(String documentReference, String operator,
    boolean expected) {
    // when
    var actual = SOME_KYC_DOCUMENT_LINK.isSameLink(documentReference, operator);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @MethodSource("linksWithAMissingField")
  void shouldRefuseALinkWithAMissingField(KycDocumentLink.KycDocumentLinkBuilder builder, String field) {
    // when / then
    assertThatThrownBy(builder::build)
      .isInstanceOf(NullPointerException.class)
      .hasMessage(field);
  }

  private static Stream<Arguments> linksWithAMissingField() {
    return Stream.of(
      Arguments.of(SOME_KYC_DOCUMENT_LINK.toBuilder().id(null), "id"),
      Arguments.of(SOME_KYC_DOCUMENT_LINK.toBuilder().publicId(null), "publicId"),
      Arguments.of(SOME_KYC_DOCUMENT_LINK.toBuilder().exchangeId(null), "exchangeId"),
      Arguments.of(SOME_KYC_DOCUMENT_LINK.toBuilder().idempotencyKey(null), "idempotencyKey"),
      Arguments.of(SOME_KYC_DOCUMENT_LINK.toBuilder().documentReference(null), "documentReference"),
      Arguments.of(SOME_KYC_DOCUMENT_LINK.toBuilder().operator(null), "operator"),
      Arguments.of(SOME_KYC_DOCUMENT_LINK.toBuilder().linkedAt(null), "linkedAt"));
  }
}

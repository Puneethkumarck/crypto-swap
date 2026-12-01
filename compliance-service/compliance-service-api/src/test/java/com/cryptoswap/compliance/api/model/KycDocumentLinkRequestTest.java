package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_KYC_DOCUMENT_LINK_REQUEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class KycDocumentLinkRequestTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = FACTORY.getValidator();

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @Test
  void shouldAcceptACompleteRequest() {
    // when
    var actual = violationsOf(SOME_KYC_DOCUMENT_LINK_REQUEST);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptADocumentReferenceOfTwoHundredAndFiftySixCharacters() {
    // given
    var request = SOME_KYC_DOCUMENT_LINK_REQUEST.toBuilder().documentReference("d".repeat(256)).build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidKycDocumentLinkRequestProvider.class)
  void shouldRefuseAnInvalidRequest(KycDocumentLinkRequest request, String field, String message) {
    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of(field, message));
  }

  @Test
  void shouldRefuseABlankDocumentReference() {
    // given
    var request = SOME_KYC_DOCUMENT_LINK_REQUEST.toBuilder().documentReference(" ").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of("documentReference",
      "must not be blank; must not start or end with a space"));
  }

  @Test
  void shouldRefuseADocumentReferenceWithALoneSurrogate() {
    // given
    var request = SOME_KYC_DOCUMENT_LINK_REQUEST.toBuilder().documentReference("passport-\udc00.pdf").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of("documentReference", "must be well-formed Unicode"));
  }

  @Test
  void shouldRefuseAnOperatorWithALoneSurrogate() {
    // given
    var request = SOME_KYC_DOCUMENT_LINK_REQUEST.toBuilder().operator("ops-\ud800").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of("operator", "must be well-formed Unicode"));
  }

  @Test
  void shouldAcceptADocumentReferenceWithACharacterOutsideTheBasicPlane() {
    // given
    var request = SOME_KYC_DOCUMENT_LINK_REQUEST.toBuilder().documentReference("passport-😀.pdf").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  private static Map<String, String> violationsOf(KycDocumentLinkRequest request) {
    return VALIDATOR.validate(request).stream()
      .collect(Collectors.toMap(violation -> violation.getPropertyPath().toString(),
        ConstraintViolation::getMessage, (first, second) -> first.compareTo(second) < 0
          ? first + "; " + second
          : second + "; " + first));
  }
}

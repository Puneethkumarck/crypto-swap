package com.cryptoswap.ledger.api.model;

import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static com.cryptoswap.ledger.api.model.PostingFixtures.unassignedPostingRequestedEventBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PostingRequestedEventTest {

  private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void shouldAcceptTheLargestAmountTheLedgerHolds() {
    // given
    var largest = new BigDecimal("99999999999999999999.999999999999999999");
    var request = postingRequestedEventBuilder().entries(List.of(
      debit(Account.CUSTODY, Asset.ETH, largest.toPlainString()),
      credit(Account.OWED_TO_GUESTS, Asset.ETH, largest.toPlainString()))).build();

    // when
    var actual = VALIDATOR.validate(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptARequestWithADepositAddressAndNoExchange() {
    // when
    var actual = VALIDATOR.validate(unassignedPostingRequestedEventBuilder().build());

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAWellFormedRequest() {
    // when
    var actual = VALIDATOR.validate(postingRequestedEventBuilder().build());

    // then
    assertThat(actual).isEmpty();
  }

  static Stream<Arguments> brokenRequests() {
    var entry = debit(Account.CUSTODY, Asset.BTC, "0.5");
    return Stream.of(
      Arguments.of(postingRequestedEventBuilder().depositAddress("").build(), "depositAddress"),
      Arguments.of(postingRequestedEventBuilder().depositAddress(" ").build(), "depositAddress"),
      Arguments.of(postingRequestedEventBuilder().depositAddress("bc1q address").build(), "depositAddress"),
      Arguments.of(postingRequestedEventBuilder().depositAddress("a".repeat(129)).build(), "depositAddress"),
      Arguments.of(postingRequestedEventBuilder().reference(" ").build(), "reference"),
      Arguments.of(postingRequestedEventBuilder().reference("r".repeat(129)).build(), "reference"),
      Arguments.of(postingRequestedEventBuilder().description("").build(), "description"),
      Arguments.of(postingRequestedEventBuilder().description("d".repeat(256)).build(), "description"),
      Arguments.of(postingRequestedEventBuilder().entries(null).build(), "entries"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry)).build(), "entries"),
      Arguments.of(postingRequestedEventBuilder().entries(Collections.nCopies(101, entry)).build(), "entries"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().amount(BigDecimal.ZERO).build())).build(), "entries[1].amount"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        credit(Account.OWED_TO_GUESTS, Asset.BTC, "-0.5"))).build(), "entries[1].amount"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().account(null).build())).build(), "entries[1].account"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().side(null).build())).build(), "entries[1].side"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().asset(null).build())).build(), "entries[1].asset"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().amount(null).build())).build(), "entries[1].amount"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().amount(new BigDecimal("100000000000000000000")).build())).build(), "entries[1].amount"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().amount(new BigDecimal("0.0000000000000000001")).build())).build(), "entries[1].amount"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().amount(new BigDecimal("1E+999999999")).build())).build(), "entries[1].amount"),
      Arguments.of(postingRequestedEventBuilder().entries(List.of(entry,
        entry.toBuilder().amount(new BigDecimal("1E+2147483647")).build())).build(), "entries[1].amount"));
  }

  @ParameterizedTest
  @MethodSource("brokenRequests")
  void shouldRefuseARequestThatBreaksTheContract(PostingRequestedEvent request, String path) {
    // when
    var actual = VALIDATOR.validate(request).stream().map(ConstraintViolation::getPropertyPath).map(Object::toString)
      .distinct()
      .toList();

    // then
    assertThat(actual).containsExactly(path);
  }
}

package com.cryptoswap.compliance.infrastructure.db.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_BTC_ADDRESS;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.btcAddressScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.github.f4b6a3.uuid.UuidCreator;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ComplianceRecordRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final ComplianceRecordRepository repository;

  @Autowired
  ComplianceRecordRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, ComplianceRecordRepository repository) {
    super(objectMapper);
    this.repository = repository;
  }

  @Test
  void shouldReturnTheSavedScreening() {
    // given
    var screening = btcAddressScreeningBuilder().exchangeId(UUID.randomUUID()).build();

    // when
    var saved = repository.save(screening);

    // then
    assertThat(saved).usingRecursiveComparison().isEqualTo(screening);
  }

  @Test
  void shouldFindTheFirstSettledScreeningOfAReferenceAndSkipUnavailableOnes() {
    // given
    var exchangeId = UUID.randomUUID();
    var reference = exchangeId + ":RECIPIENT_ADDRESS";
    var unavailableFirst = btcAddressScreeningBuilder().exchangeId(exchangeId).reference(reference)
      .result(ScreeningResult.UNAVAILABLE).decision(Decision.REFUSE)
      .screenedAt(SOME_SCREENED_AT).build();
    var clear = btcAddressScreeningBuilder().exchangeId(exchangeId).reference(reference).result(ScreeningResult.CLEAR)
      .decision(Decision.PROCEED)
      .screenedAt(SOME_SCREENED_AT.plusSeconds(30)).build();
    var unavailableLate = btcAddressScreeningBuilder().exchangeId(exchangeId).reference(reference)
      .result(ScreeningResult.UNAVAILABLE).decision(Decision.REFUSE)
      .screenedAt(SOME_SCREENED_AT.plusSeconds(35)).build();
    var flaggedLater = btcAddressScreeningBuilder().exchangeId(exchangeId).reference(reference)
      .result(ScreeningResult.FLAGGED).decision(Decision.REFUSE)
      .screenedAt(SOME_SCREENED_AT.plusSeconds(40)).build();
    List.of(unavailableFirst, clear, unavailableLate, flaggedLater).forEach(repository::save);
    repository.save(btcAddressScreeningBuilder().exchangeId(exchangeId).reference(reference + ":OTHER")
      .screenedAt(SOME_SCREENED_AT.minusSeconds(60)).build());

    // when
    var actual = repository.findFirstSettled(reference);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(Optional.of(clear));
  }

  @Test
  void shouldFindNothingSettledWhileEveryScreeningOfAReferenceWasUnavailable() {
    // given
    var reference = UUID.randomUUID() + ":RECIPIENT_ADDRESS";
    repository.save(btcAddressScreeningBuilder().reference(reference).result(ScreeningResult.UNAVAILABLE).build());

    // when
    var actual = repository.findFirstSettled(reference);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldFindTheFirstScreeningOfAReferenceEvenWhenItWasUnavailable() {
    // given
    var reference = UUID.randomUUID() + ":REFUND_SCREENING_TRIGGERED:1";
    var unavailable = repository.save(btcAddressScreeningBuilder().reference(reference)
      .result(ScreeningResult.UNAVAILABLE).screenedAt(SOME_SCREENED_AT.minusSeconds(60)).build());
    repository.save(btcAddressScreeningBuilder().reference(reference).result(ScreeningResult.CLEAR)
      .decision(Decision.PROCEED).build());

    // when
    var actual = repository.findFirstByReference(reference);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(Optional.of(unavailable));
  }

  @Test
  void shouldFindNoScreeningOfAnUnknownReference() {
    // when
    var actual = repository.findFirstByReference(UUID.randomUUID() + ":REFUND_SCREENING_TRIGGERED:1");

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"upper", "spaces"})
  void shouldTellReferencesApartByteForByte(String variant) {
    // given
    var reference = UUID.randomUUID() + ":refund_address:creation";
    repository.save(btcAddressScreeningBuilder().reference(reference).result(ScreeningResult.CLEAR)
      .decision(Decision.PROCEED).build());
    var asked = "upper".equals(variant) ? reference.toUpperCase(Locale.ROOT) : reference + "  ";

    // when
    var actual = repository.findFirstSettled(asked);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldReadAScreeningRecordedBeforeReferences() {
    // given
    var exchangeId = UUID.randomUUID();
    var unreferenced = new AddressScreening(UuidCreator.getTimeBased(), UuidCreator.getTimeBased(), exchangeId, null,
      null, Asset.BTC, SOME_BTC_ADDRESS, ScreeningResult.CLEAR, Decision.PROCEED, SOME_SCREENED_AT);
    repository.save(unreferenced);

    // when
    var actual = repository.findByExchangeId(exchangeId);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(unreferenced));
  }

  @Test
  void shouldListEveryScreeningOfAnExchangeOldestFirst() {
    // given
    var exchangeId = UUID.randomUUID();
    var later = btcAddressScreeningBuilder().exchangeId(exchangeId).result(ScreeningResult.CLEAR)
      .decision(Decision.PROCEED)
      .screenedAt(SOME_SCREENED_AT.plusSeconds(30)).build();
    var earlier = btcAddressScreeningBuilder().exchangeId(exchangeId).result(ScreeningResult.UNAVAILABLE)
      .screenedAt(SOME_SCREENED_AT).build();
    repository.save(later);
    repository.save(earlier);
    repository.save(btcAddressScreeningBuilder().exchangeId(UUID.randomUUID()).build());

    // when
    var actual = repository.findByExchangeId(exchangeId);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(earlier, later));
  }

  @Test
  void shouldFindAScreeningOfAnUnassignedDepositByItsReferenceAndInNoExchangesRecord() {
    // given
    var depositId = UUID.randomUUID();
    var reference = depositId + ":RETURN_DESTINATION:U0123456789abcdef";
    var screening = AddressScreening.createNew(reference, ScreeningSubject.unassignedDeposit(depositId), Asset.BTC,
      SOME_BTC_ADDRESS, ScreeningResult.CLEAR, Decision.PROCEED, SOME_SCREENED_AT);
    repository.save(screening);

    // when
    var actual = repository.findFirstSettled(reference);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(Optional.of(screening));
    assertThat(repository.findByExchangeId(depositId)).isEmpty();
  }

  @Test
  void shouldFindNothingForAReferenceNeverScreened() {
    // when
    var actual = repository.findFirstSettled(UUID.randomUUID() + ":RECIPIENT_ADDRESS");

    // then
    assertThat(actual).isEmpty();
  }
}

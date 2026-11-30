package com.cryptoswap.compliance.infrastructure.db;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.AddressScreening;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.Decision;
import com.cryptoswap.compliance.domain.screening.ScreeningResult;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ComplianceRecordRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String ADDRESS = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq";
  private static final Instant SCREENED_AT = Instant.parse("2026-11-30T10:15:30.123456Z");

  private final ComplianceRecordRepository repository;

  @Autowired
  ComplianceRecordRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, ComplianceRecordRepository repository) {
    super(objectMapper);
    this.repository = repository;
  }

  @Test
  void shouldReturnTheSavedScreening() {
    // given
    var screening = new AddressScreening(UUID.randomUUID(), Asset.BTC, ADDRESS, ScreeningResult.FLAGGED,
      Decision.REFUSE, SCREENED_AT);

    // when
    var saved = repository.save(screening);

    // then
    assertThat(saved).usingRecursiveComparison().isEqualTo(screening);
  }

  @Test
  void shouldFindTheLatestScreeningOfAnExchangeAssetAndAddress() {
    // given
    var exchangeId = UUID.randomUUID();
    var earlier = new AddressScreening(exchangeId, Asset.BTC, ADDRESS, ScreeningResult.UNAVAILABLE,
      Decision.REFUSE, SCREENED_AT);
    var latest = new AddressScreening(exchangeId, Asset.BTC, ADDRESS, ScreeningResult.CLEAR, Decision.PROCEED,
      SCREENED_AT.plusSeconds(30));
    repository.save(earlier);
    repository.save(latest);
    repository.save(new AddressScreening(exchangeId, Asset.ETH, ADDRESS, ScreeningResult.FLAGGED, Decision.REFUSE,
      SCREENED_AT.plusSeconds(60)));
    repository.save(new AddressScreening(UUID.randomUUID(), Asset.BTC, ADDRESS, ScreeningResult.FLAGGED,
      Decision.REFUSE, SCREENED_AT.plusSeconds(60)));

    // when
    var actual = repository.findLatest(exchangeId, Asset.BTC, ADDRESS);

    // then
    assertThat(actual).get().usingRecursiveComparison().isEqualTo(latest);
  }

  @Test
  void shouldListEveryScreeningOfAnExchangeOldestFirst() {
    // given
    var exchangeId = UUID.randomUUID();
    var later = new AddressScreening(exchangeId, Asset.ETH, ADDRESS, ScreeningResult.CLEAR, Decision.PROCEED,
      SCREENED_AT.plusSeconds(30));
    var earlier = new AddressScreening(exchangeId, Asset.ETH, ADDRESS, ScreeningResult.UNAVAILABLE,
      Decision.REFUSE, SCREENED_AT);
    repository.save(later);
    repository.save(earlier);
    repository.save(new AddressScreening(UUID.randomUUID(), Asset.ETH, ADDRESS, ScreeningResult.FLAGGED,
      Decision.REFUSE, SCREENED_AT));

    // when
    var actual = repository.findByExchangeId(exchangeId);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(earlier, later));
  }

  @Test
  void shouldFindNothingForAnExchangeNeverScreened() {
    // when
    var actual = repository.findLatest(UUID.randomUUID(), Asset.USDT, ADDRESS);

    // then
    assertThat(actual).isEmpty();
  }
}

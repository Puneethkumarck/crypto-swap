package com.cryptoswap.compliance.infrastructure.db.screening;

import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.depositScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class DepositScreeningRepositoryIntegrationTest extends FullContextIntegrationTest {

  private final ComplianceRecordRepository repository;

  @Autowired
  DepositScreeningRepositoryIntegrationTest(ObjectMapper objectMapper, ComplianceRecordRepository repository) {
    super(objectMapper);
    this.repository = repository;
  }

  @Test
  void shouldReturnTheSavedScreening() {
    // given
    var screening = depositScreeningBuilder().exchangeId(UUID.randomUUID()).reference(newReference()).build();

    // when
    var saved = repository.saveDeposit(screening);

    // then
    assertThat(saved).usingRecursiveComparison().isEqualTo(screening);
  }

  // DECIMAL(38, 18): an amount of 18 decimals keeps every digit, and an Ether amount reads back as it was written.
  @Test
  void shouldKeepEveryDigitOfAnEtherAmount() {
    // given
    var amount = new CryptoAmount(new BigDecimal("12345678901234567890.123456789012345678"), Asset.ETH);
    var screening = depositScreeningBuilder().exchangeId(UUID.randomUUID()).reference(newReference())
      .transaction(new DepositTransaction("0x52908400098527886E0F7030069857D2E4169EE7", "0xabc", amount)).build();
    repository.saveDeposit(screening);

    // when
    var actual = repository.findDepositByReference(screening.reference());

    // then
    assertThat(actual).get().extracting(found -> found.transaction().amount()).isEqualTo(amount);
  }

  @Test
  void shouldRefuseASecondScreeningUnderTheSameReference() {
    // given
    var reference = newReference();
    repository.saveDeposit(depositScreeningBuilder().exchangeId(UUID.randomUUID()).reference(reference).build());
    var second = depositScreeningBuilder().exchangeId(UUID.randomUUID()).reference(reference)
      .result(ScreeningResult.CLEAR).decision(Decision.PROCEED).build();

    // when
    var thrown = catchThrowable(() -> repository.saveDeposit(second));

    // then
    assertThat(thrown).isInstanceOf(DuplicateScreeningReferenceException.class)
      .hasMessage("A screening is already on record under reference " + reference);
  }

  // An amount the column cannot hold breaks no unique key: it is not taken for another delivery's record.
  @Test
  void shouldNotTakeAnotherIntegrityFailureForADuplicate() {
    // given
    var amount = new CryptoAmount(new BigDecimal("1e21"), Asset.ETH);
    var screening = depositScreeningBuilder().exchangeId(UUID.randomUUID()).reference(newReference())
      .transaction(new DepositTransaction("0x52908400098527886E0F7030069857D2E4169EE7", "0xabc", amount)).build();

    // when
    var thrown = catchThrowable(() -> repository.saveDeposit(screening));

    // then
    assertThat(thrown).isInstanceOf(DataIntegrityViolationException.class)
      .isNotInstanceOf(DuplicateScreeningReferenceException.class);
  }

  @Test
  void shouldFindAScreeningByItsReferenceExactly() {
    // given
    var reference = newReference();
    var screening = repository.saveDeposit(depositScreeningBuilder().exchangeId(UUID.randomUUID())
      .reference(reference).build());

    // when
    var exact = repository.findDepositByReference(reference);
    var otherCase = repository.findDepositByReference(reference.toUpperCase(Locale.ROOT));
    var trailingSpace = repository.findDepositByReference(reference + " ");

    // then
    assertThat(exact).get().usingRecursiveComparison().isEqualTo(screening);
    assertThat(otherCase).isEmpty();
    assertThat(trailingSpace).isEmpty();
  }

  @Test
  void shouldListTheDepositScreeningsOfAnExchangeOldestFirst() {
    // given
    var exchangeId = UUID.randomUUID();
    var later = depositScreeningBuilder().exchangeId(exchangeId).reference(newReference())
      .screenedAt(SOME_SCREENED_AT.plusSeconds(30)).build();
    var earlier = depositScreeningBuilder().exchangeId(exchangeId).reference(newReference())
      .screenedAt(SOME_SCREENED_AT).build();
    repository.saveDeposit(later);
    repository.saveDeposit(earlier);
    repository.saveDeposit(depositScreeningBuilder().exchangeId(UUID.randomUUID()).reference(newReference()).build());

    // when
    var actual = repository.findDepositsByExchangeId(exchangeId);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(earlier, later));
  }

  private static String newReference() {
    return "ref-" + UUID.randomUUID().toString().toLowerCase(Locale.ROOT);
  }
}

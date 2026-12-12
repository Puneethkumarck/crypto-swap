package com.cryptoswap.compliance.infrastructure.db.screening;

import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.infrastructure.db.screening.mapper.AddressScreeningEntityMapper;
import com.cryptoswap.compliance.infrastructure.db.screening.mapper.DepositScreeningEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ComplianceRecordRepositoryAdapter implements ComplianceRecordRepository {

  private static final Set<ScreeningResult> SETTLED = EnumSet.of(ScreeningResult.CLEAR, ScreeningResult.FLAGGED);
  static final String REFERENCE_KEY = "uk_deposit_screening_reference";

  private final AddressScreeningJpaRepository repository;
  private final AddressScreeningEntityMapper mapper;
  private final DepositScreeningJpaRepository depositRepository;
  private final DepositScreeningEntityMapper depositMapper;

  @Override
  public AddressScreening save(AddressScreening screening) {
    return mapper.toDomain(repository.save(mapper.toEntity(screening)));
  }

  @Override
  public Optional<AddressScreening> findFirstSettled(String reference) {
    return repository.findFirstByReferenceAndResultInOrderByScreenedAtAscIdAsc(reference, SETTLED)
      .map(mapper::toDomain);
  }

  @Override
  public Optional<AddressScreening> findFirstByReference(String reference) {
    return repository.findFirstByReferenceOrderByScreenedAtAscIdAsc(reference).map(mapper::toDomain);
  }

  @Override
  public List<AddressScreening> findByExchangeId(UUID exchangeId) {
    return repository.findByExchangeIdOrderByScreenedAtAscIdAsc(exchangeId).stream()
      .map(mapper::toDomain)
      .toList();
  }

  @Override
  public DepositScreening saveDeposit(DepositScreening screening) {
    try {
      return depositMapper.toDomain(depositRepository.saveAndFlush(depositMapper.toEntity(screening)));
    } catch (DataIntegrityViolationException e) {
      if (String.valueOf(e.getMostSpecificCause().getMessage()).contains(REFERENCE_KEY)) {
        throw DuplicateScreeningReferenceException.onRecord(screening.reference(), e);
      }
      throw e;
    }
  }

  @Override
  public Optional<DepositScreening> findDepositByReference(String reference) {
    return depositRepository.findByReference(reference).map(depositMapper::toDomain);
  }

  @Override
  public List<DepositScreening> findDepositsByExchangeId(UUID exchangeId) {
    return depositRepository.findByExchangeIdOrderByScreenedAtAscIdAsc(exchangeId).stream()
      .map(depositMapper::toDomain)
      .toList();
  }
}

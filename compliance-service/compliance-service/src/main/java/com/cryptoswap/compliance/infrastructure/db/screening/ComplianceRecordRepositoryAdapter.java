package com.cryptoswap.compliance.infrastructure.db.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.infrastructure.db.screening.mapper.AddressScreeningEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class ComplianceRecordRepositoryAdapter implements ComplianceRecordRepository {

  private static final Set<ScreeningResult> SETTLED = EnumSet.of(ScreeningResult.CLEAR, ScreeningResult.FLAGGED);

  private final AddressScreeningJpaRepository repository;
  private final AddressScreeningEntityMapper mapper;

  @Override
  @Transactional
  public AddressScreening save(AddressScreening screening) {
    return mapper.toDomain(repository.save(mapper.toEntity(screening)));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<AddressScreening> findFirstSettled(UUID exchangeId, Asset asset, String address) {
    return repository.findFirstByExchangeIdAndAssetAndAddressAndResultInOrderByScreenedAtAscIdAsc(exchangeId, asset,
      address, SETTLED).map(mapper::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public List<AddressScreening> findByExchangeId(UUID exchangeId) {
    return repository.findByExchangeIdOrderByScreenedAtAscIdAsc(exchangeId).stream()
      .map(mapper::toDomain)
      .toList();
  }
}

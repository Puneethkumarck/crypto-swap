package com.cryptoswap.compliance.infrastructure.db;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.AddressScreening;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import lombok.RequiredArgsConstructor;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class ComplianceRecordRepositoryAdapter implements ComplianceRecordRepository {

  private final AddressScreeningJpaRepository repository;
  private final AddressScreeningEntityMapper mapper;

  @Override
  @Transactional
  public AddressScreening save(AddressScreening screening) {
    return mapper.toDomain(repository.save(mapper.toEntity(screening)));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<AddressScreening> findLatest(UUID exchangeId, Asset asset, String address) {
    return repository.findFirstByExchangeIdAndAssetAndAddressOrderByScreenedAtDescIdDesc(exchangeId, asset, address)
      .map(mapper::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public List<AddressScreening> findByExchangeId(UUID exchangeId) {
    return repository.findByExchangeIdOrderByScreenedAtAscIdAsc(exchangeId).stream()
      .map(mapper::toDomain)
      .toList();
  }
}

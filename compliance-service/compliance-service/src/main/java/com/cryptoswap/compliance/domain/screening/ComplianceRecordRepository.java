package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ComplianceRecordRepository {

  AddressScreening save(AddressScreening screening);

  Optional<AddressScreening> findLatest(UUID exchangeId, Asset asset, String address);

  List<AddressScreening> findByExchangeId(UUID exchangeId);
}

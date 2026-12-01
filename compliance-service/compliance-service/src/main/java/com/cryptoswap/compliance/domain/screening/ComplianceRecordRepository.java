package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ComplianceRecordRepository {

  AddressScreening save(AddressScreening screening);

  // The first clear or flagged screening of this Exchange, Asset and address: the decision that stands.
  // Unavailable screenings are skipped, whenever they were recorded.
  Optional<AddressScreening> findFirstSettled(UUID exchangeId, Asset asset, String address);

  List<AddressScreening> findByExchangeId(UUID exchangeId);

  // Throws DuplicateScreeningReferenceException when a deposit screening is already on record under its reference.
  DepositScreening saveDeposit(DepositScreening screening) throws DuplicateScreeningReferenceException;

  Optional<DepositScreening> findDepositByReference(String reference);

  List<DepositScreening> findDepositsByExchangeId(UUID exchangeId);
}

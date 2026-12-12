package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ComplianceRecordRepository {

  AddressScreening save(AddressScreening screening);

  Optional<AddressScreening> findFirstSettled(String reference);

  Optional<AddressScreening> findFirstByReference(String reference);

  List<AddressScreening> findByExchangeId(UUID exchangeId);

  DepositScreening saveDeposit(DepositScreening screening) throws DuplicateScreeningReferenceException;

  Optional<DepositScreening> findDepositByReference(String reference);

  List<DepositScreening> findDepositsByExchangeId(UUID exchangeId);
}

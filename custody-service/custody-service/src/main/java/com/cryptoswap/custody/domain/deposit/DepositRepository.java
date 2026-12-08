package com.cryptoswap.custody.domain.deposit;

import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import java.util.List;
import java.util.Optional;

public interface DepositRepository {

  Optional<Deposit> findByTransferIdAndAddress(String transferId, String address);

  List<Deposit> findByTransferId(String transferId);

  Deposit save(Deposit deposit);
}

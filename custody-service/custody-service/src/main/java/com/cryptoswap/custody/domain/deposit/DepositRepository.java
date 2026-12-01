package com.cryptoswap.custody.domain.deposit;

import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import java.util.Optional;

public interface DepositRepository {

  Optional<Deposit> findByTransferIdAndAddress(String transferId, String address);

  Deposit save(Deposit deposit);
}

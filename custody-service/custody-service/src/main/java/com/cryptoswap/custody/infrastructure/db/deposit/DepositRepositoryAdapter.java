package com.cryptoswap.custody.infrastructure.db.deposit;

import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.infrastructure.db.deposit.mapper.DepositEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DepositRepositoryAdapter implements DepositRepository {

  private final DepositJpaRepository deposits;
  private final DepositEntityMapper mapper;

  @Override
  public Optional<Deposit> findByTransferIdAndAddress(String transferId, String address) {
    return deposits.findByTransferIdAndAddress(transferId, address).map(mapper::toDomain);
  }

  // Flushed at once, as the pool lock clears the persistence context (DepositAddressRepositoryAdapter).
  @Override
  public Deposit save(Deposit deposit) {
    return mapper.toDomain(deposits.saveAndFlush(mapper.toEntity(deposit)));
  }
}

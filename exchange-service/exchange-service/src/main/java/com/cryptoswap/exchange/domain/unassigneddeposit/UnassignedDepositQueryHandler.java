package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositPage;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.query.ListUnassignedDepositsQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UnassignedDepositQueryHandler {

  private final UnassignedDepositRepository deposits;

  @Transactional(readOnly = true)
  public UnassignedDepositPage list(ListUnassignedDepositsQuery query) {
    return deposits.findAll(query);
  }
}

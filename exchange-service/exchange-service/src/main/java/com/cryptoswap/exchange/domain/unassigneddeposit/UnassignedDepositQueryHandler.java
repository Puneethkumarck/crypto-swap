package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositPage;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.query.ListUnassignedDepositsQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Reads the unassigned deposits; changes nothing.
@Service
@RequiredArgsConstructor
public class UnassignedDepositQueryHandler {

  private final UnassignedDepositRepository deposits;

  // A page of every unassigned deposit, newest first seen first.
  @Transactional(readOnly = true)
  public UnassignedDepositPage list(ListUnassignedDepositsQuery query) {
    return deposits.findAll(query);
  }
}

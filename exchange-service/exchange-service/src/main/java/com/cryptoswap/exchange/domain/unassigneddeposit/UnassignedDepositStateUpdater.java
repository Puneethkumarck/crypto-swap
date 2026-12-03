package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositChangeResult;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Service;

// Chains an unassigned deposit's changes (Architecture Standards, Inbound event flow): each step is applied to the
// deposit the step before it left, and every result is returned in order, so each intermediate event is published.
// The last result holds the final deposit, which the caller saves once.
@Service
public class UnassignedDepositStateUpdater {

  public List<UnassignedDepositChangeResult> apply(UnassignedDeposit deposit,
    List<Function<UnassignedDeposit, UnassignedDepositChangeResult>> steps) {
    var results = new ArrayList<UnassignedDepositChangeResult>();
    var current = deposit;
    for (var step : steps) {
      var result = step.apply(current);
      results.add(result);
      current = result.unassignedDeposit();
    }
    return List.copyOf(results);
  }
}

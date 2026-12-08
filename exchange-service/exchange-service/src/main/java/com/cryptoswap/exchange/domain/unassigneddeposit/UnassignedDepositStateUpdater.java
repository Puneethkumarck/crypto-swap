package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositChangeResult;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Service;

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

package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Service;

@Service
public class ExchangeStateUpdater {

  public List<ExchangeChangeResult> apply(Exchange exchange, List<Function<Exchange, ExchangeChangeResult>> steps) {
    var results = new ArrayList<ExchangeChangeResult>();
    var current = exchange;
    for (var step : steps) {
      var result = step.apply(current);
      results.add(result);
      current = result.exchange();
    }
    return List.copyOf(results);
  }
}

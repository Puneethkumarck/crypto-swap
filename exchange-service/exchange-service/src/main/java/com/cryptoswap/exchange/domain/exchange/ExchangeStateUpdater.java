package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Service;

// Chains an Exchange's changes (Architecture Standards, Inbound event flow): each step is applied to the Exchange
// the step before it left, and every result is returned in order, so each intermediate event is published. The
// last result holds the final Exchange, which the caller saves once.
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

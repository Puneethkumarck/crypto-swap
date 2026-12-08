package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SweepRequester {

  private final ExchangeRepository exchanges;
  private final FundingAddressProvider fundingAddresses;
  private final ExchangeCommandHandler commandHandler;

  public ResultWait requestSweep(UUID exchangeId) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.hasBeen(Exchange.Stage.SWEEP_TRIGGERED)) {
      log.info("Sweep already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return commandHandler.sweepWait(exchange);
    }
    var fundingAddress = fundingAddresses.fundingAddressOf(exchange.pair().send());
    return commandHandler.requestSweep(exchangeId, fundingAddress);
  }
}

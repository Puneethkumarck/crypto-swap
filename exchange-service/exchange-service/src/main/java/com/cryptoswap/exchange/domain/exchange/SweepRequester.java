package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Requests the sweep of an Exchange's clear deposit (ADR-0002). The Venue's funding address is read from
// venue-service first, outside any transaction, and then the command handler records the sweep and its request in
// one. Once the sweep is requested, venue-service is not asked again and nothing changes, so the Activity can run
// again. A venue-service failure is thrown before anything changes; the Workflow decides whether the Activity is
// tried again (ADR-0024).
@Slf4j
@Service
@RequiredArgsConstructor
public class SweepRequester {

  private final ExchangeRepository exchanges;
  private final FundingAddressProvider fundingAddresses;
  private final ExchangeCommandHandler commandHandler;

  // Returns what the Workflow waits for. Throws ExchangeNotFoundException when no Exchange has the ID.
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

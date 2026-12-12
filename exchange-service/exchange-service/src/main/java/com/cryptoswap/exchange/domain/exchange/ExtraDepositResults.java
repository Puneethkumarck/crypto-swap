package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExtraDepositResults {

  private final ExchangeRepository exchanges;
  private final ExtraDepositWorkflowSignals signals;
  private final ExchangeCommandHandler commandHandler;

  public boolean postingResult(UUID exchangeId, String reference, PostingOutcome outcome) {
    if (!ExtraDeposit.isExtraDepositReference(reference)) {
      return false;
    }
    recordOf(exchangeId, reference).ifPresent(record -> {
      if (record.wasClosed() && record.awaitedReference().filter(reference::equals).isEmpty()) {
        log.error("Posting result for a closed extra deposit that awaits no such reference dropped; an operator "
          + "must reconcile it exchangeId={} transferId={} reference={}", exchangeId, record.transferId(), reference);
      } else if (record.wasClosed()) {
        commandHandler.applyExtraDepositPosting(exchangeId, record.transferId(), reference, outcome);
      } else {
        signals.postingResult(exchangeId, record.transferId(), reference, outcome);
      }
    });
    return true;
  }

  public boolean transferResult(UUID exchangeId, String reference, TransferResult result) {
    if (!ExtraDeposit.isExtraDepositReference(reference)) {
      return false;
    }
    transferOf(exchangeId, reference)
      .ifPresent(transferId -> signals.transferResult(exchangeId, transferId, reference, result));
    return true;
  }

  public boolean screeningResult(UUID exchangeId, String reference, ScreeningDecision decision) {
    if (!ExtraDeposit.isExtraDepositReference(reference)) {
      return false;
    }
    transferOf(exchangeId, reference)
      .ifPresent(transferId -> signals.screeningResult(exchangeId, transferId, reference, decision));
    return true;
  }

  private Optional<String> transferOf(UUID exchangeId, String reference) {
    return recordOf(exchangeId, reference).map(ExtraDeposit::transferId);
  }

  private Optional<ExtraDeposit> recordOf(UUID exchangeId, String reference) {
    var record = exchanges.findByPublicId(exchangeId).flatMap(exchange -> exchange.extraDepositByReference(reference));
    if (record.isEmpty()) {
      log.error("Result for no extra deposit of the Exchange dropped; an operator must reconcile it exchangeId={} "
        + "reference={}", exchangeId, reference);
    }
    return record;
  }
}

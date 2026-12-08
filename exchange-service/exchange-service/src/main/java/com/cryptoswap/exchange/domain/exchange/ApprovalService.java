package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ActionSecretRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ApprovalNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalService {

  private final ExchangeRepository exchanges;
  private final ActionCredentials credentials;
  private final ExchangeCommandHandler commandHandler;
  private final Clock clock;

  public Exchange answer(UUID exchangeId, ApprovalAnswer answer, String actionSecret, IdempotencyKey key) {
    if (!answer.isGuestAnswer()) {
      throw new IllegalArgumentException("A Guest approves or declines, got " + answer);
    }
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (!credentials.admits(exchange, actionSecret)) {
      log.info("Answer refused, the action secret is not the Exchange's exchangeId={}", exchangeId);
      throw ActionSecretRefusedException.of(exchangeId);
    }
    if (exchange.approvalAnsweredWith(answer, key)) {
      log.info("Answer already given with this key exchangeId={} answer={}", exchangeId, answer);
      return exchange;
    }
    if (!exchange.awaitsApproval(clock)) {
      log.info("Answer refused, none is wanted exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      throw ApprovalNotWantedException.of(exchangeId);
    }
    return commandHandler.answerApproval(exchangeId, answer, key);
  }
}

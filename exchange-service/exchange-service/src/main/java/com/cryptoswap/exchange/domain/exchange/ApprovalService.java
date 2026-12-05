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

// Takes the Guest's answer to the new Estimate of an Exchange in Awaiting Approval (#32). The action secret, or an
// action token made for the Exchange (ActionCredentials, #41), is checked before anything else, so a caller without it
// learns nothing of the Exchange's Stage (ADR-0009). A retry with the Idempotency-Key and answer already recorded is
// answered with the Exchange as it is (Architecture standard, Idempotency keys); then the Exchange must still wait for
// an answer, before its deadline, and the command handler records it. The secret and its hash are never logged.
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalService {

  private final ExchangeRepository exchanges;
  private final ActionCredentials credentials;
  private final ExchangeCommandHandler commandHandler;
  private final Clock clock;

  // Returns the Exchange with the answer recorded. Throws ExchangeNotFoundException when no Exchange has the ID,
  // ActionSecretRefusedException when it is neither the Exchange's secret nor one of its tokens, IdempotencyException
  // when the key came with the other answer, and ApprovalNotWantedException when it waits for no answer or its deadline
  // has passed.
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

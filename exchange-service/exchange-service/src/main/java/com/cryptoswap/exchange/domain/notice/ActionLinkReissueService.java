package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ActionLinkNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exchange.ActionTokenGenerator;
import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenPurpose;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkOrder;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActionLinkReissueService {

  private final ExchangeRepository exchanges;
  private final ActionLinkReissueRepository reissues;
  private final ActionLinkReissueCommandHandler commandHandler;
  private final ActionTokenGenerator tokenGenerator;
  private final ActionTokenRepository tokens;
  private final NoticeComposer composer;
  private final EmailSender sender;
  private final Clock clock;

  public ActionLinkReissue reissue(UUID exchangeId, ActionLinkOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    var existing = reissues.find(exchange.id(), order.idempotencyKey());
    if (existing.isPresent() && !existing.get().isFor(order)) {
      throw IdempotencyException.actionLinkKeyReused(order.idempotencyKey());
    }
    if (existing.isPresent() && existing.get().settled()) {
      log.info("Action link reissue replayed exchangeId={}", exchangeId);
      return existing.get();
    }
    if (!exchange.awaitsApproval(clock) && !exchange.awaitsRefundAddress()) {
      log.info("Action link reissue refused, nothing awaited exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      throw ActionLinkNotWantedException.of(exchangeId);
    }
    var reissue = existing.orElseGet(() -> commandHandler.order(exchange.id(), exchangeId, order, operator));
    var token = tokenGenerator.next();
    tokens.save(new IssuedActionToken(exchange.id(), token.hash(), ActionTokenPurpose.OPERATOR_REISSUE,
      clock.instant()));
    var settled = commandHandler.settle(reissue,
      sender.send(composer.composeReissue(exchange, order.email(), token)));
    log.info("Action link reissued exchangeId={} outcome={}", exchangeId, settled.outcome());
    return settled;
  }
}

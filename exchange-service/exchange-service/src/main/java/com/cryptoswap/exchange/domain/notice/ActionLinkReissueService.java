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

// An operator emails a Guest a new action link (#43), to an address the operator entered, once they have checked the
// deposit is the Guest's. Not transactional, so no transaction is held across the email vendor's call. The Exchange
// is read (404). A key used for another address or reason is refused (422), and a settled order is answered as it is.
// An Exchange that waits for no answer is refused (409). A new order commits with its operator action. Then a new
// token's hash commits, so the link works on arrival, and the email is sent and its outcome recorded. When the vendor
// cannot be reached the order stays unsettled, and a retry with its key sends again with another token, the earlier
// ones staying valid (ADR-0028). The address does not become the Exchange's email. Neither it nor the token is logged.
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

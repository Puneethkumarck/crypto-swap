package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.ActionTokenGenerator;
import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.notice.model.core.Notice;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// The Notifier (ADR-0007, #41): for each Status change on the Status topic, sends the Exchange's email the notice now
// due, decided from the Exchange record, since a Status alone does not say whether the Guest is asked anything (Refund
// Pending also covers a refund in flight). Each Exchange gets each notice at most once: a recorded notice is never
// sent again. A notice that asks for an answer carries a new action token, whose hash commits before the email is
// sent, so its link works on arrival; a send that fails is tried again with another token, and the earlier ones stay
// valid, since one of those emails may have gone out. No transaction is held across the vendor call. Neither the
// email address nor a token is logged.
@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeStatusChangedHandler implements EventHandler<ExchangeStatusChanged> {

  private final ExchangeRepository exchanges;
  private final NoticeRepository notices;
  private final ActionTokenGenerator tokenGenerator;
  private final ActionTokenRepository tokens;
  private final NoticeComposer composer;
  private final EmailSender sender;
  private final Clock clock;

  // Throws ExchangeNotFoundException when no Exchange has the event's ID, and the EmailSender's failures.
  @Override
  public void handle(ExchangeStatusChanged event) {
    var exchange = exchanges.findByPublicId(event.publicId())
      .orElseThrow(() -> ExchangeNotFoundException.of(event.publicId()));
    if (exchange.email() == null) {
      log.info("No notice, the Exchange has no email exchangeId={} status={}", event.publicId(), event.status());
      return;
    }
    var due = noticeDue(event.status(), exchange);
    if (due.isEmpty()) {
      log.debug("No notice due exchangeId={} status={}", event.publicId(), event.status());
      return;
    }
    var kind = due.get();
    if (notices.find(exchange.id(), kind).isPresent()) {
      log.info("Notice already recorded exchangeId={} kind={}", event.publicId(), kind);
      return;
    }
    var receipt = sender.send(composer.compose(exchange, kind, tokenFor(exchange, kind)));
    var notice = Notice.of(exchange.id(), kind, receipt, clock.instant());
    if (!notices.record(notice)) {
      log.info("Notice already recorded by another delivery exchangeId={} kind={}", event.publicId(), kind);
      return;
    }
    switch (notice.outcome()) {
      case SENT -> log.info("Notice sent exchangeId={} kind={}", event.publicId(), kind);
      case UNDELIVERABLE -> log.warn("Notice not deliverable to the Exchange's email exchangeId={} kind={}",
        event.publicId(), kind);
    }
  }

  private Optional<NoticeKind> noticeDue(Exchange.Status status, Exchange exchange) {
    return switch (status) {
      case AWAITING_APPROVAL -> exchange.awaitsApproval(clock)
        ? Optional.of(NoticeKind.APPROVAL_NEEDED)
        : Optional.empty();
      case REFUND_PENDING -> exchange.awaitsRefundAddress()
        ? Optional.of(NoticeKind.REFUND_ADDRESS_NEEDED)
        : Optional.empty();
      case FINISHED -> exchange.status() == Exchange.Status.FINISHED
        ? Optional.of(NoticeKind.FINISHED)
        : Optional.empty();
      case WAITING, CONFIRMING, EXCHANGING, SENDING, VERIFYING, FAILED, REFUNDED, EXPIRED -> Optional.empty();
    };
  }

  private @Nullable ActionToken tokenFor(Exchange exchange, NoticeKind kind) {
    var purpose = kind.tokenPurpose();
    if (purpose == null) {
      return null;
    }
    var token = tokenGenerator.next();
    tokens.save(new IssuedActionToken(exchange.id(), token.hash(), purpose, clock.instant()));
    return token;
  }
}

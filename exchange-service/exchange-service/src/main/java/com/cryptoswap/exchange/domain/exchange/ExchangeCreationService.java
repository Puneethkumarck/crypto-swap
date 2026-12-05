package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.creationlimit.CreationLimiter;
import com.cryptoswap.exchange.domain.creationlimit.model.core.ClientAddress;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.creationpause.CreationPauseQueryHandler;
import com.cryptoswap.exchange.domain.estimate.Estimator;
import com.cryptoswap.exchange.domain.exceptions.CreationPausedException;
import com.cryptoswap.exchange.domain.exceptions.CreationRateLimitedException;
import com.cryptoswap.exchange.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.RecipientAddressRefusedException;
import com.cryptoswap.exchange.domain.exceptions.TooManyOpenExchangesException;
import com.cryptoswap.exchange.domain.exchange.model.CreationOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.CreateExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Creates an Exchange for a Guest. Not transactional: it asks other services first and opens one
// transaction at the end (Architecture standard, transaction boundaries). The key is bound to the
// Exchange ID before any other service is asked, so a retry reuses the Exchange ID and custody-service
// returns the same Deposit Address. Every check that can refuse the creation runs before the
// Deposit Address is taken; a pause of the pair (#35) is checked first, after a replay is answered, so
// a paused pair asks no other service while an Exchange already created is still returned. The limits per IP key
// (#46, ADR-0027) come next, before the Estimate; a paused or replayed creation is no attempt. An empty Deposit
// Address pool refuses the creation, and like every refusal leaves no Exchange.
@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeCreationService {

  private final CreationRequestRepository creationRequests;
  private final CreationPauseQueryHandler creationPauses;
  private final CreationLimiter creationLimiter;
  private final ExchangeRepository exchanges;
  private final Estimator estimator;
  private final AddressValidator addressValidator;
  private final RecipientScreening recipientScreening;
  private final DepositAddressProvider depositAddresses;
  private final ExchangeCommandHandler commandHandler;

  public CreationOutcome create(CreateExchange request, ClientAddress from) {
    var candidate = new CreationRequest(request.channel(), request.idempotencyKey(), request.payloadHash(),
      Exchange.newExchangeId());
    var bound = creationRequests.bind(candidate);
    if (!bound.sameRequestAs(candidate)) {
      throw IdempotencyException.keyReused(request.idempotencyKey());
    }
    var exchangeId = bound.exchangeId();
    var recorded = exchanges.findByPublicId(exchangeId);
    if (recorded.isPresent()) {
      log.info("Creation replayed exchangeId={}", exchangeId);
      return CreationOutcome.replayed(recorded.get());
    }
    if (creationPauses.isPaused(request.pair())) {
      log.info("Creation refused, paused for the pair exchangeId={} pair={}", exchangeId, request.pair());
      throw CreationPausedException.forPair(request.pair());
    }
    var ipKey = admit(exchangeId, from);
    var estimate = estimator.estimate(request.pair(), request.entered());
    check(InvalidAddressException.Role.RECIPIENT, request.pair().receive(), request.recipientAddress());
    var refundAddress = request.refundAddress();
    if (refundAddress != null) {
      check(InvalidAddressException.Role.REFUND, request.pair().send(), refundAddress);
    }
    if (recipientScreening.screen(exchangeId, request.pair().receive(),
      request.recipientAddress()) != ScreeningDecision.PROCEED) {
      log.info("Creation refused by screening exchangeId={}", exchangeId);
      throw RecipientAddressRefusedException.byScreening();
    }
    String depositAddress;
    try {
      depositAddress = depositAddresses.assign(exchangeId, request.pair().send());
    } catch (DepositAddressPoolEmptyException e) {
      log.info("Creation refused, no Deposit Address free exchangeId={} asset={}", exchangeId, request.pair().send());
      throw e;
    }
    var created = new NewExchange(exchangeId, request, estimate, depositAddress, ipKey);
    try {
      var exchange = commandHandler.create(created);
      log.info("Exchange created exchangeId={}", exchangeId);
      return CreationOutcome.created(exchange);
    } catch (ExchangeAlreadyExistsException e) {
      log.info("Creation met a concurrent duplicate exchangeId={}", exchangeId);
      return CreationOutcome.replayed(exchanges.findByPublicId(exchangeId).orElseThrow(() -> e));
    }
  }

  private IpKey admit(UUID exchangeId, ClientAddress from) {
    try {
      return creationLimiter.admit(from);
    } catch (CreationRateLimitedException e) {
      log.info("Creation refused, too many attempts from its IP key exchangeId={}", exchangeId);
      throw e;
    } catch (TooManyOpenExchangesException e) {
      log.info("Creation refused, too many Exchanges of its IP key wait for a deposit exchangeId={}", exchangeId);
      throw e;
    }
  }

  private void check(InvalidAddressException.Role role, Asset asset, String address) {
    var verdict = addressValidator.validate(asset, address);
    if (verdict != AddressVerdict.VALID) {
      throw InvalidAddressException.of(role, asset, verdict);
    }
  }
}

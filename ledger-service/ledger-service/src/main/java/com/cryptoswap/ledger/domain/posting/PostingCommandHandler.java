package com.cryptoswap.ledger.domain.posting;

import com.cryptoswap.ledger.domain.EventHandler;
import com.cryptoswap.ledger.domain.EventPublisher;
import com.cryptoswap.ledger.domain.exceptions.ReferenceReusedException;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRefusal;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRequest;
import com.cryptoswap.ledger.domain.posting.model.core.PostingResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Posts or refuses one Posting request and reports the result, in one transaction. A request whose reference was
// already handled with the same content changes nothing and reports nothing; one that reuses a reference with
// different content is refused as a fault.
@Slf4j
@Component
@RequiredArgsConstructor
public class PostingCommandHandler implements EventHandler<PostingRequest> {

  private final PostingRepository postingRepository;
  private final PostingRefusalRepository refusalRepository;
  private final EventPublisher<PostingResult> eventPublisher;
  private final Clock clock;

  @Override
  @Transactional
  public void handle(PostingRequest request) {
    var fingerprint = request.fingerprint();
    var handled = postingRepository.findByReference(request.reference()).map(Posting::fingerprint)
      .or(() -> refusalRepository.findByReference(request.reference()).map(PostingRefusal::fingerprint));
    if (handled.isPresent()) {
      requireSameRequest(request, handled.get(), fingerprint);
      return;
    }
    eventPublisher.publish(postOrRefuse(request));
  }

  private PostingResult postOrRefuse(PostingRequest request) {
    var now = clock.instant();
    var refusal = Posting.refusalReasonOf(request);
    if (refusal.isPresent()) {
      var refused = refusalRepository.save(PostingRefusal.createNew(request, refusal.get(), now));
      log.info("Posting request refused reference={} exchangeId={} reason={}", request.reference(),
        request.exchangeId(),
        refused.reason());
      return PostingResult.refused(refused);
    }
    var posting = postingRepository.save(Posting.createNew(request, now));
    log.info("Posting request posted reference={} exchangeId={} postingId={}", request.reference(),
      request.exchangeId(),
      posting.publicId());
    return PostingResult.posted(posting);
  }

  private static void requireSameRequest(PostingRequest request, String handledFingerprint, String fingerprint) {
    if (!handledFingerprint.equals(fingerprint)) {
      throw ReferenceReusedException.of(request.reference());
    }
    log.info("Posting request already handled, redelivery ignored reference={} exchangeId={}", request.reference(),
      request.exchangeId());
  }
}

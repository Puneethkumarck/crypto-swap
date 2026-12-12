package com.cryptoswap.exchange.domain.writeoff;

import com.cryptoswap.exchange.domain.EventHandler;
import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.WriteOffNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPosted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WriteOffPostedHandler implements EventHandler<WriteOffPosted> {

  private final WriteOffRepository writeOffs;
  private final EventPublisher<StateChangedEvent> publisher;
  private final Clock clock;

  @Override
  @Transactional
  public void handle(WriteOffPosted event) {
    var writeOff = writeOffs.getAndLock(WriteOff.publicIdOfReference(event.reference()))
      .filter(found -> found.hasSubject(event.exchangeId(), event.depositAddress()))
      .orElseThrow(() -> WriteOffNotFoundException.ofReference(event.reference()));
    var from = writeOff.getCurrentState();
    if (!writeOff.awaitedReference().map(event.reference()::equals).orElse(false)) {
      log.info("Posting result the write-off no longer waits on ignored publicId={} reference={} status={}",
        writeOff.publicId(), event.reference(), from);
      return;
    }
    var change = writeOff.posted(event.outcome(), clock);
    var changed = change.writeOff();
    writeOffs.save(changed);
    publisher.publish(change.event());
    if (event.outcome() == PostingOutcome.REFUSED) {
      log.error("ledger-service refused a write-off's Posting, it waits for an operator's retry publicId={} "
        + "reference={}", writeOff.publicId(), event.reference());
    }
    log.info("Write-off status changed publicId={} from={} to={}", writeOff.publicId(), from,
      changed.getCurrentState());
  }
}

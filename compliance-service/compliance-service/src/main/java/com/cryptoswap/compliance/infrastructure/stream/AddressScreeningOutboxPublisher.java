package com.cryptoswap.compliance.infrastructure.stream;

import com.cryptoswap.compliance.domain.EventPublisher;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreenedEvent;
import com.cryptoswap.compliance.infrastructure.stream.mapper.AddressScreeningEventMapper;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class AddressScreeningOutboxPublisher implements EventPublisher<AddressScreenedEvent> {

  private final Outbox outbox;
  private final AddressScreeningEventMapper mapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(AddressScreenedEvent event) {
    outbox.schedule(mapper.toEvent(event), event.exchangeId().toString());
  }
}

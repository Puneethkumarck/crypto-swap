package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.EventHandler;
import com.cryptoswap.compliance.domain.exceptions.ReusedScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreeningRequestedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AddressScreeningRequestedEventHandler implements EventHandler<AddressScreeningRequestedEvent> {

  private final ScreeningProvider screeningProvider;
  private final AddressScreeningQueryHandler queryHandler;
  private final AddressScreeningCommandHandler commandHandler;

  @Override
  public void handle(AddressScreeningRequestedEvent request) {
    var subject = ScreeningSubject.exchange(request.exchangeId());
    var recorded = queryHandler.findFirstByReference(request.reference());
    if (recorded.isPresent()) {
      var earlier = recorded.get();
      if (!earlier.screens(subject, request.asset(), request.address())) {
        throw ReusedScreeningReferenceException.forAnotherAddress(request.reference(), earlier.subject(), subject);
      }
      log.info("Address screening {} of Exchange {} already on record: {}", request.reference(),
        request.exchangeId(), earlier.decision());
      return;
    }
    var result = screeningProvider.screenAddress(request.asset(), request.address());
    var screening = commandHandler.recordAndPublish(request, result);
    log.info("Address screening {} of Exchange {} screened {}: {}", request.reference(), request.exchangeId(),
      result, screening.decision());
  }
}

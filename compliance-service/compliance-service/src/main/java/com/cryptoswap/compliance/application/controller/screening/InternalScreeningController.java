package com.cryptoswap.compliance.application.controller.screening;

import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.application.controller.screening.mapper.RecipientAddressScreeningMapper;
import com.cryptoswap.compliance.domain.screening.RecipientAddressScreeningService;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/screenings")
@RequiredArgsConstructor
class InternalScreeningController {

  private final RecipientAddressScreeningService screeningService;
  private final RecipientAddressScreeningMapper mapper;

  @PostMapping("/recipient-address")
  ScreeningDecisionResponse screenRecipientAddress(@Valid @RequestBody RecipientAddressScreeningRequest request) {
    var subject = mapper.subjectOf(request);
    var decision = screeningService.screen(request.reference(), subject, mapper.toDomain(request.asset()),
      request.address());
    return mapper.toResponse(subject, decision);
  }
}

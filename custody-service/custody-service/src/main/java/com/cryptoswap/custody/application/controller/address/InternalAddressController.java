package com.cryptoswap.custody.application.controller.address;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.cryptoswap.custody.application.controller.address.mapper.AddressApiMapper;
import com.cryptoswap.custody.domain.address.AddressValidator;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Internal route (ADR-0017). A POST because the address travels in the body; it changes nothing.
@RestController
@RequestMapping("/internal/v1")
@RequiredArgsConstructor
public class InternalAddressController {

  private final AddressValidator addressValidator;
  private final AddressApiMapper mapper;

  @PostMapping("/address-validations")
  public AddressValidationResponse validate(@Valid @RequestBody ValidateAddressRequest request) {
    return mapper.toResponse(addressValidator.validate(mapper.toAsset(request.asset()), request.address()));
  }
}

package com.cryptoswap.exchange.application.controller.ops;

import com.cryptoswap.exchange.api.model.CreationPauseRequest;
import com.cryptoswap.exchange.api.model.CreationPauseResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsMapper;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.application.security.Roles;
import com.cryptoswap.exchange.domain.creationpause.CreationPauseCommandHandler;
import com.cryptoswap.exchange.domain.creationpause.CreationPauseQueryHandler;
import lombok.RequiredArgsConstructor;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// Ops Console routes that pause and resume the creation of new Exchanges, for all pairs or one, and list
// what is paused (#3, story 81; ADR-0025). The operator is the one whose key admitted the request.
@RestController
@RequiredArgsConstructor
class CreationPauseController {

  private final CreationPauseCommandHandler commandHandler;
  private final CreationPauseQueryHandler queryHandler;
  private final OpsMapper mapper;

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.CREATION_PAUSES, produces = MediaType.APPLICATION_JSON_VALUE)
  List<CreationPauseResponse> creationPauses() {
    return queryHandler.listPaused().stream().map(mapper::toResponse).toList();
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.PAUSE_CREATION, consumes = MediaType.APPLICATION_JSON_VALUE)
  ResponseEntity<Void> pauseCreation(@AuthenticationPrincipal Operator operator,
    @Valid @RequestBody CreationPauseRequest request) {
    commandHandler.pause(mapper.toScope(request), mapper.toUserDetails(operator), request.reason());
    return ResponseEntity.noContent().build();
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.RESUME_CREATION, consumes = MediaType.APPLICATION_JSON_VALUE)
  ResponseEntity<Void> resumeCreation(@AuthenticationPrincipal Operator operator,
    @Valid @RequestBody CreationPauseRequest request) {
    commandHandler.resume(mapper.toScope(request), mapper.toUserDetails(operator), request.reason());
    return ResponseEntity.noContent().build();
  }
}

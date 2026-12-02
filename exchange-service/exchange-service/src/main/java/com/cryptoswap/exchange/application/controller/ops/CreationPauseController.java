package com.cryptoswap.exchange.application.controller.ops;

import com.cryptoswap.exchange.api.model.CreationPauseRequest;
import com.cryptoswap.exchange.api.model.CreationPauseResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsMapper;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.application.security.Roles;
import com.cryptoswap.exchange.domain.creationpause.CreationPauseCommandHandler;
import com.cryptoswap.exchange.domain.creationpause.CreationPauseQueryHandler;
import com.cryptoswap.exchange.domain.creationpause.model.query.ListCreationPausesQuery;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Ops Console routes that pause and resume the creation of new Exchanges, for all pairs or one, and list
// what is paused a page at a time (#3, story 81; ADR-0025). The operator is the one whose key admitted the
// request. A page out of bounds is refused with 400 rather than clamped (Architecture standard).
@RestController
@RequiredArgsConstructor
class CreationPauseController {

  // ListCreationPausesQuery.DEFAULT_SIZE, as the text an annotation needs.
  private static final String DEFAULT_SIZE = "20";

  private final CreationPauseCommandHandler commandHandler;
  private final CreationPauseQueryHandler queryHandler;
  private final OpsMapper mapper;

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.CREATION_PAUSES, produces = MediaType.APPLICATION_JSON_VALUE)
  PagedModel<CreationPauseResponse> creationPauses(
    @RequestParam(defaultValue = "0") @Min(0) @Max(ListCreationPausesQuery.MAX_PAGE) int page,
    @RequestParam(defaultValue = DEFAULT_SIZE) @Min(1) @Max(ListCreationPausesQuery.MAX_SIZE) int size) {
    var found = queryHandler.listPaused(new ListCreationPausesQuery(page, size));
    var content = found.items().stream().map(mapper::toResponse).toList();
    return new PagedModel<>(new PageImpl<>(content, PageRequest.of(found.page(), found.size()), found.total()));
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

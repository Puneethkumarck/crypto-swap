package com.cryptoswap.exchange.application.controller.ops;

import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsMapper;
import com.cryptoswap.exchange.application.security.Roles;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionQueryHandler;
import com.cryptoswap.exchange.domain.operatoraction.model.query.ListOperatorActionsQuery;
import lombok.RequiredArgsConstructor;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// The Ops Console route that reads a subject's operator actions, newest first, a page at a time (#3,
// story 74). A page out of bounds is refused with 400 rather than clamped (Architecture standard).
@RestController
@RequiredArgsConstructor
class OperatorActionController {

  // ListOperatorActionsQuery.DEFAULT_SIZE, as the text an annotation needs.
  private static final String DEFAULT_SIZE = "20";

  private final OperatorActionQueryHandler queryHandler;
  private final OpsMapper mapper;

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.OPERATOR_ACTIONS, produces = MediaType.APPLICATION_JSON_VALUE)
  PagedModel<OperatorActionResponse> operatorActions(
    @RequestParam SubjectType subjectType,
    @RequestParam @NotBlank @Size(max = 64) String subject,
    @RequestParam(defaultValue = "0") @Min(0) @Max(ListOperatorActionsQuery.MAX_PAGE) int page,
    @RequestParam(defaultValue = DEFAULT_SIZE) @Min(1) @Max(ListOperatorActionsQuery.MAX_SIZE) int size) {
    var found = queryHandler.list(new ListOperatorActionsQuery(mapper.toSubject(subjectType, subject), page, size));
    var content = found.items().stream().map(mapper::toResponse).toList();
    return new PagedModel<>(new PageImpl<>(content, PageRequest.of(found.page(), found.size()), found.total()));
  }
}

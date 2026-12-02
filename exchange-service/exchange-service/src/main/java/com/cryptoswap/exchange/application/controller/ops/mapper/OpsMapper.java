package com.cryptoswap.exchange.application.controller.ops.mapper;

import com.cryptoswap.exchange.api.model.CreationPauseRequest;
import com.cryptoswap.exchange.api.model.CreationPauseResponse;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.creationpause.model.core.StatusHistory;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import java.time.Instant;
import java.time.ZonedDateTime;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// Between the Ops Console's contract and the domain. The operator always comes from the key that
// admitted the request, never from the body.
@Mapper
public interface OpsMapper {

  Asset toDomain(com.cryptoswap.exchange.api.model.Asset asset);

  SubjectType toDomain(com.cryptoswap.exchange.api.model.SubjectType subjectType);

  // Both sides given name one pair, neither names all pairs; the request's validation refuses one side.
  default CreationScope toScope(CreationPauseRequest request) {
    var send = request.send();
    var receive = request.receive();
    return send == null || receive == null
      ? CreationScope.ALL
      : CreationScope.of(new Pair(toDomain(send), toDomain(receive)));
  }

  default OperatorActionSubject toSubject(com.cryptoswap.exchange.api.model.SubjectType type, String reference) {
    return new OperatorActionSubject(toDomain(type), reference);
  }

  default UserDetails toUserDetails(Operator operator) {
    return new UserDetails(operator.name());
  }

  default CreationPauseResponse toResponse(CreationPause pause) {
    return toResponse(pause.scope(), pause.lastChange());
  }

  @Mapping(target = "send", source = "scope.pair.send")
  @Mapping(target = "receive", source = "scope.pair.receive")
  @Mapping(target = "pausedBy", source = "change.changedBy.name")
  @Mapping(target = "reason", source = "change.reason")
  @Mapping(target = "pausedAt", source = "change.changedAt")
  CreationPauseResponse toResponse(CreationScope scope, StatusHistory change);

  @Mapping(target = "id", source = "publicId")
  @Mapping(target = "operator", source = "operator.name")
  @Mapping(target = "subjectType", source = "subject.type")
  @Mapping(target = "subject", source = "subject.reference")
  OperatorActionResponse toResponse(OperatorAction action);

  default Instant toInstant(ZonedDateTime time) {
    return time.toInstant();
  }
}

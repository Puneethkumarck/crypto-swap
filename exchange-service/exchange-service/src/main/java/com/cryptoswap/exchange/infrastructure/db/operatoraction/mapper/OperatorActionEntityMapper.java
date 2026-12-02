package com.cryptoswap.exchange.infrastructure.db.operatoraction.mapper;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.infrastructure.db.operatoraction.OperatorActionEntity;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The subject is stored as its type and reference, the operator as their name.
@Mapper(imports = {Objects.class, OperatorActionSubject.class})
public interface OperatorActionEntityMapper {

  @Mapping(target = "operator", source = "operator.name")
  @Mapping(target = "subjectType", source = "subject.type")
  @Mapping(target = "subject", source = "subject.reference")
  OperatorActionEntity toEntity(OperatorAction action);

  @Mapping(target = "subject", expression = "java(new OperatorActionSubject("
    + "Objects.requireNonNull(entity.getSubjectType()), Objects.requireNonNull(entity.getSubject())))")
  OperatorAction toDomain(OperatorActionEntity entity);

  default UserDetails toUserDetails(String name) {
    return new UserDetails(name);
  }
}

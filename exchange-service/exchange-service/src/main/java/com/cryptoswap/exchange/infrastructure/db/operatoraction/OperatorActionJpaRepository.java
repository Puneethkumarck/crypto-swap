package com.cryptoswap.exchange.infrastructure.db.operatoraction;

import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface OperatorActionJpaRepository extends JpaRepository<OperatorActionEntity, UUID> {

  Page<OperatorActionEntity> findBySubjectTypeAndSubjectOrderByActedAtDescIdDesc(SubjectType subjectType,
    String subject, Pageable pageable);

  Optional<OperatorActionEntity> findByActionAndSubjectTypeAndSubjectAndIdempotencyKey(OperatorActionType action,
    SubjectType subjectType, String subject, String idempotencyKey);
}

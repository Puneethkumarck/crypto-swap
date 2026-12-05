package com.cryptoswap.exchange.infrastructure.db.reissue;

import org.springframework.data.jpa.repository.JpaRepository;

interface ActionLinkReissueJpaRepository extends JpaRepository<ActionLinkReissueEntity, ActionLinkReissueKey> {
}

package com.cryptoswap.exchange.infrastructure.db.notice;

import org.springframework.data.jpa.repository.JpaRepository;

interface NoticeJpaRepository extends JpaRepository<NoticeEntity, NoticeKey> {
}

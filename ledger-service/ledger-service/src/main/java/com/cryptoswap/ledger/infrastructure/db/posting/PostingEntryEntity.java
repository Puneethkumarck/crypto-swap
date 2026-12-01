package com.cryptoswap.ledger.infrastructure.db.posting;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import com.cryptoswap.ledger.domain.posting.model.core.Side;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "posting_entry")
@Getter
@Setter
@NoArgsConstructor
public class PostingEntryEntity {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(length = 36)
  private @Nullable UUID id;

  // The entry's position in its Posting, from 0.
  @Column(nullable = false)
  private int line;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private @Nullable Account account;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private @Nullable Side side;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private @Nullable Asset asset;

  @Column(nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;
}

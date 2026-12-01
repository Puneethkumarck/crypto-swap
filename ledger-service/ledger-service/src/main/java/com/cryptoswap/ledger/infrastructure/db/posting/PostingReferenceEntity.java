package com.cryptoswap.ledger.infrastructure.db.posting;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

// A reference the Ledger has handled, posted or refused.
@Entity
@Table(name = "posting_reference")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class PostingReferenceEntity {

  @Id
  @Column(length = 128)
  private @Nullable String reference;

  @Column(name = "handled_at", nullable = false)
  private @Nullable Instant handledAt;
}

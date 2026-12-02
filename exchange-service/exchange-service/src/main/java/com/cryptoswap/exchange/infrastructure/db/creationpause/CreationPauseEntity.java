package com.cryptoswap.exchange.infrastructure.db.creationpause;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "exchange_creation_pause")
@Getter
@Setter
@NoArgsConstructor
public class CreationPauseEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  // ALL, or a pair such as BTC-ETH.
  @Column(name = "scope", nullable = false, length = 16)
  private @Nullable String scope;

  // The last entry of the history, kept in its own column for listing what is paused.
  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private CreationPause.@Nullable Status status;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "exchange_creation_pause_history", joinColumns = @JoinColumn(name = "creation_pause_id"))
  @OrderColumn(name = "position")
  private List<StatusHistoryEmbeddable> statusHistory = new ArrayList<>();

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}

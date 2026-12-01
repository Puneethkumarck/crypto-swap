package com.cryptoswap.ledger.infrastructure.db.posting;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.posting.model.core.Account;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.io.Serializable;
import java.math.BigDecimal;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.jspecify.annotations.Nullable;

// A row of account_balance_view: debits minus credits of one account in one Asset, over every Posting.
@Entity
@Immutable
@Table(name = "account_balance_view")
@Getter
@NoArgsConstructor
public class AccountBalanceViewEntity {

  @EmbeddedId
  private @Nullable Key key;

  @Column(name = "debit_minus_credit", nullable = false)
  private @Nullable BigDecimal debitMinusCredit;

  @Embeddable
  @Getter
  @NoArgsConstructor
  public static class Key implements Serializable {

    private static final long serialVersionUID = 1L;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private @Nullable Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private @Nullable Asset asset;

    @Override
    public boolean equals(@Nullable Object other) {
      return other instanceof Key key && account == key.account && asset == key.asset;
    }

    @Override
    public int hashCode() {
      return java.util.Objects.hash(account, asset);
    }
  }
}

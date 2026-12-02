package com.cryptoswap.exchange.domain.operatoraction.model;

import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import java.util.List;
import java.util.Objects;

// One page of a subject's operator actions, newest first, with the total the subject has.
public record OperatorActionPage(List<OperatorAction> items, int page, int size, long total) {

  public OperatorActionPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}

package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ApprovalJson(
  String freshReceive,
  Asset asset,
  String deadline,
  @Nullable ApprovalAnswer answer,
  @Nullable UUID answerKey,
  @Nullable String answeredAt) {
}

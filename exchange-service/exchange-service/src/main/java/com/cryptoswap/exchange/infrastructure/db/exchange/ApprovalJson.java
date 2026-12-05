package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What an Exchange in Awaiting Approval waits on (#32), stored as one JSON value in its row's approval column, as the
// refund is. The fresh receive amount is a decimal string in the receive Asset.
public record ApprovalJson(
  String freshReceive,
  Asset asset,
  Instant deadline,
  @Nullable ApprovalAnswer answer,
  @Nullable UUID answerKey,
  @Nullable Instant answeredAt) {
}

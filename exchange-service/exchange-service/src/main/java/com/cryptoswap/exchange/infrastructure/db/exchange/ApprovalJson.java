package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What an Exchange in Awaiting Approval waits on (#32), stored as one JSON value in its row's approval column, as the
// refund is. The fresh receive amount is a decimal string in the receive Asset, and the deadline and the time of the
// answer are ISO-8601 strings: Jackson writes an Instant as a JSON number of seconds, which is read back as a double
// and loses the microseconds.
public record ApprovalJson(
  String freshReceive,
  Asset asset,
  String deadline,
  @Nullable ApprovalAnswer answer,
  @Nullable UUID answerKey,
  @Nullable String answeredAt) {
}

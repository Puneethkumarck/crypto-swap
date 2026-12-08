package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface TransferRepository {

  Optional<Transfer> findByReference(String idempotencyReference);

  Optional<Transfer> findByPublicId(UUID publicId);

  List<Transfer> findReturnsOf(String depositTransferId, String depositAddress);

  Optional<Transfer> findBySentReference(String reference);

  List<Transfer> findOverdue(Instant acceptedBefore, int maxAttempts, @Nullable Transfer after, int limit);

  Transfer save(Transfer transfer);
}

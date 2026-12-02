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

  // Every return of the deposit, in any state.
  List<Transfer> findReturnsOf(String depositTransferId, String depositAddress);

  // The transfer whose send, or its replacement, the vendor names by this transfer ID or hash.
  Optional<Transfer> findBySentReference(String reference);

  // Accepted sends, accepted before the time, that no operator was alerted of yet and whose alert
  // failed fewer than maxAttempts times, oldest first; after the given transfer when one is given,
  // so a run pages past transfers whose alert failed.
  List<Transfer> findOverdue(Instant acceptedBefore, int maxAttempts, @Nullable Transfer after, int limit);

  // Throws TransferRaceException when another delivery recorded the same reference first, and
  // DepositReturnedException when another return holds the deposit this one holds.
  Transfer save(Transfer transfer);
}

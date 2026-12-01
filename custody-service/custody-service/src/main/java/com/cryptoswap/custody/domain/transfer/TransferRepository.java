package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository {

  Optional<Transfer> findByReference(String idempotencyReference);

  Optional<Transfer> findByPublicId(UUID publicId);

  // Throws TransferRaceException when another delivery recorded the same reference first.
  Transfer save(Transfer transfer);
}

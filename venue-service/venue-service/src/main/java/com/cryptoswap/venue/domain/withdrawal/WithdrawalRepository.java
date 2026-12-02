package com.cryptoswap.venue.domain.withdrawal;

import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface WithdrawalRepository {

  Optional<Withdrawal> findById(UUID id);

  Optional<Withdrawal> findByPublicId(UUID publicId);

  Optional<Withdrawal> findByReference(String idempotencyReference);

  // The internal ids of at most limit withdrawals awaiting confirmation after the one given, or from
  // the first when none is, in the order they were requested.
  List<UUID> findAwaitingConfirmationAfter(@Nullable UUID after, int limit);

  // Throws WithdrawalRaceException when another withdrawal took the reference meanwhile, and Spring's
  // OptimisticLockingFailureException when the withdrawal changed since it was read.
  Withdrawal save(Withdrawal withdrawal);
}

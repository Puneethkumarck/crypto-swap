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

  List<UUID> findAwaitingConfirmationAfter(@Nullable UUID after, int limit);

  Withdrawal save(Withdrawal withdrawal);
}

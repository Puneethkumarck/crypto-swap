package com.cryptoswap.venue.domain.withdrawal;

import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalSend;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalStatus;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalOrder;
import java.time.Instant;
import java.util.Optional;

public interface VenueWithdrawals {

  VenueWithdrawalSend send(WithdrawalOrder order);

  Optional<String> find(WithdrawalOrder order, Instant firstAttemptAt);

  VenueWithdrawalStatus status(WithdrawalOrder order, Instant firstAttemptAt);
}

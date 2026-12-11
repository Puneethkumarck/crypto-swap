package com.cryptoswap.custody.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.Credit;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer.ReceiveState;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class DepositFixtures {

  public static final Instant FIRST_SEEN_AT = Instant.parse("2026-12-01T09:00:00Z");
  public static final Instant CONFIRMED_AT = Instant.parse("2026-12-01T09:30:00Z");
  public static final Clock SEEN_CLOCK = Clock.fixed(FIRST_SEEN_AT, ZoneOffset.UTC);
  public static final Clock CONFIRM_CLOCK = Clock.fixed(CONFIRMED_AT, ZoneOffset.UTC);

  public static final UUID SOME_DEPOSIT_PUBLIC_ID = UUID.fromString("019ad5e2-7c00-7000-8000-000000000001");
  public static final String SOME_TRANSFER_ID = "59cd72485007a239fb00282ed480da1f";
  public static final String OTHER_TRANSFER_ID = "6a1e2b3c4d5f60718293a4b5c6d7e8f9";
  public static final String SOME_TX_HASH = "0x8a3d7a0e5e0c2b8f4c1d9e6b7a5f3c2d1e0f9a8b7c6d5e4f3a2b1c0d9e8f7a6b";
  public static final String OTHER_TX_HASH = "0x1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90a";

  public static final TransferNotice ETH_NOTICE = new TransferNotice(Asset.ETH, SOME_TRANSFER_ID,
    WalletSource.DEPOSITS);

  public static CryptoAmount eth(String value) {
    return CryptoAmount.of(value, Asset.ETH);
  }

  public static Credit credit(String address, CryptoAmount amount) {
    return new Credit(address, amount);
  }

  public static IncomingTransfer deposit(int confirmations, Credit... credits) {
    return new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, confirmations, true, ReceiveState.LIVE,
      confirmations == 0 ? "unconfirmed" : "confirmed", List.of(credits));
  }

  public static IncomingTransfer droppedTransfer() {
    return new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 0, true, ReceiveState.DROPPED, "removed",
      List.of());
  }

  public static Deposit droppedDeposit(String address, CryptoAmount amount, @Nullable UUID exchangeId) {
    return droppedDeposit(address, amount, exchangeId, 1);
  }

  public static Deposit droppedDeposit(String address, CryptoAmount amount, @Nullable UUID exchangeId,
    int confirmations) {
    return seenDeposit(address, amount, exchangeId, confirmations).drop(droppedTransfer(), CONFIRM_CLOCK).deposit();
  }

  public static Deposit depositRecordedBefore176(String address, CryptoAmount amount, int confirmations) {
    var seen = seenDeposit(address, amount, null, confirmations);
    return new Deposit(seen.id(), seen.publicId(), seen.version(), seen.transferId(), seen.address(),
      seen.exchangeId(), seen.amount(), seen.transactionHash(), seen.confirmations(), null, seen.firstSeenAt(),
      seen.updatedAt(), seen.statusHistory());
  }

  public static Deposit seenDeposit(String address, CryptoAmount amount, @Nullable UUID exchangeId,
    int confirmations) {
    return seenDeposit(address, amount, exchangeId, confirmations, SEEN_CLOCK);
  }

  public static Deposit seenDeposit(String address, CryptoAmount amount, @Nullable UUID exchangeId,
    int confirmations, Clock clock) {
    return Deposit.createNew(deposit(confirmations, credit(address, amount)), credit(address, amount), exchangeId,
      WebhookFixtures.TEST_THRESHOLDS.requiredFor(amount.asset()), clock).deposit();
  }
}

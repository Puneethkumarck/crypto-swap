package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffAction;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffOrder;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class WriteOffFixtures {

  public static final CryptoAmount WRITE_OFF_AMOUNT = new CryptoAmount(new BigDecimal("0.01"), Asset.BTC);
  public static final String WRITE_OFF_REASON = "Deposit dropped after its return was sent";
  public static final String WRITE_OFF_ORIGIN = SOME_EXCHANGE_ID + ":X0123456789:DROPPED";
  public static final String WRITE_OFF_DEPOSIT_ADDRESS = "bc1qwrite0off0deposit0address0for0tests0q8x7k2";

  public static final String APPROVE_KEY = "approve-1-checked";
  public static final String REJECT_KEY = "reject-1-raised-in-error";
  public static final String RETRY_KEY = "retry-1-ledger-fixed";
  public static final String OTHER_RETRY_KEY = "retry-2-ledger-fixed";
  public static final String APPROVE_REASON = "Checked against custody";
  public static final String REJECT_REASON = "Raised in error";
  public static final String RETRY_REASON = "Ledger fixed";

  public static final WriteOffOrder APPROVAL = new WriteOffOrder(APPROVE_KEY, WriteOffAction.APPROVE, APPROVE_REASON,
    ALICE_USER);
  public static final WriteOffOrder REJECTION = new WriteOffOrder(REJECT_KEY, WriteOffAction.REJECT, REJECT_REASON,
    BOB_USER);
  public static final WriteOffOrder RETRY = new WriteOffOrder(RETRY_KEY, WriteOffAction.RETRY, RETRY_REASON,
    ALICE_USER);
  public static final WriteOffOrder SECOND_RETRY = new WriteOffOrder(OTHER_RETRY_KEY, WriteOffAction.RETRY,
    RETRY_REASON, ALICE_USER);

  public static RecordWriteOffBuilder recordWriteOffBuilder() {
    return recordWriteOff()
      .origin(WRITE_OFF_ORIGIN)
      .exchangeId(SOME_EXCHANGE_ID)
      .depositAddress(null)
      .amount(WRITE_OFF_AMOUNT)
      .creditedAccount(LedgerAccount.CUSTODY)
      .reason(WRITE_OFF_REASON);
  }

  @Builder(builderMethodName = "recordWriteOff", builderClassName = "RecordWriteOffBuilder")
  private static RecordWriteOff newRecordWriteOff(String origin, @Nullable UUID exchangeId,
    @Nullable String depositAddress, CryptoAmount amount, LedgerAccount creditedAccount, String reason) {
    return new RecordWriteOff(origin, exchangeId, depositAddress, amount, creditedAccount, reason);
  }

  public static WriteOff pendingWriteOff() {
    return pendingWriteOff(recordWriteOffBuilder().build());
  }

  public static WriteOff pendingWriteOff(RecordWriteOff command) {
    return WriteOff.createNew(command, SOME_DEPOSIT_CLOCK).writeOff();
  }

  public static WriteOff pendingShortfallWriteOff(String origin) {
    return pendingWriteOff(recordWriteOffBuilder().origin(origin).build());
  }

  public static WriteOff pendingWriteOffOfADepositNoExchangeHolds() {
    return pendingWriteOff(recordWriteOffBuilder().exchangeId(null).depositAddress(WRITE_OFF_DEPOSIT_ADDRESS)
      .origin(WRITE_OFF_DEPOSIT_ADDRESS + ":DROPPED").build());
  }

  public static WriteOff approvedWriteOff() {
    return approvedWriteOff(pendingWriteOff());
  }

  public static WriteOff approvedWriteOff(WriteOff pending) {
    return pending.ordered(APPROVAL, SOME_ACTION_CLOCK).writeOff();
  }

  public static WriteOff rejectedWriteOff() {
    return pendingWriteOff().ordered(REJECTION, SOME_ACTION_CLOCK).writeOff();
  }

  public static WriteOff postedWriteOff() {
    return approvedWriteOff().posted(PostingOutcome.POSTED, SOME_DROP_CLOCK).writeOff();
  }

  public static WriteOff refusedWriteOff() {
    return refusedWriteOff(pendingWriteOff());
  }

  public static WriteOff refusedWriteOff(WriteOff pending) {
    return approvedWriteOff(pending).posted(PostingOutcome.REFUSED, SOME_DROP_CLOCK).writeOff();
  }

  public static WriteOff retriedWriteOff() {
    return refusedWriteOff().ordered(RETRY, SOME_ACTION_CLOCK).writeOff();
  }

  public static WriteOff refusedAgainWriteOff() {
    return retriedWriteOff().posted(PostingOutcome.REFUSED, SOME_DROP_CLOCK).writeOff();
  }

  public static String firstReference(WriteOff writeOff) {
    return writeOff.publicId() + ":WRITE_OFF_POSTING_TRIGGERED";
  }

  public static String retriedReference(WriteOff writeOff, int number) {
    return firstReference(writeOff) + ":" + number;
  }

  public static RecordWriteOff extraDepositDropLoss(UUID exchangeId, String transferId, CryptoAmount amount) {
    return new RecordWriteOff(exchangeId + ":" + ExtraDeposit.REFERENCE_MARK + ExtraDeposit.referenceHashOf(transferId)
      + ":DROPPED", exchangeId, null, amount, LedgerAccount.CUSTODY, ExtraDeposit.DROPPED_AFTER_RETURN);
  }

  public static RecordWriteOff unassignedDepositDropLoss(String transferId, String depositAddress,
    CryptoAmount amount) {
    return new RecordWriteOff(UnassignedDeposit.keyOf(transferId, depositAddress) + ":DROPPED", null, depositAddress,
      amount, LedgerAccount.CUSTODY, UnassignedDeposit.DROPPED_AFTER_RETURN);
  }
}

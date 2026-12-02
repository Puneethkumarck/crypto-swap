package com.cryptoswap.custody.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferClaim;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class TransferFixtures {

  public static final Instant REQUESTED_AT = Instant.parse("2026-12-01T11:00:00Z");
  public static final Instant SETTLED_AT = Instant.parse("2026-12-01T11:00:03Z");
  // When the vendor reports the accepted send confirmed on chain.
  public static final Instant CONFIRMED_AT = Instant.parse("2026-12-01T11:20:00Z");
  // Past the claim a request takes at REQUESTED_AT: its delivery died.
  public static final Instant CLAIM_ENDED_AT = Instant.parse("2026-12-01T11:01:00Z");
  public static final Clock REQUEST_CLOCK = Clock.fixed(REQUESTED_AT, ZoneOffset.UTC);
  public static final Clock SETTLE_CLOCK = Clock.fixed(SETTLED_AT, ZoneOffset.UTC);
  public static final Clock CLAIM_ENDED_CLOCK = Clock.fixed(CLAIM_ENDED_AT, ZoneOffset.UTC);
  public static final Clock CONFIRM_CLOCK = Clock.fixed(CONFIRMED_AT, ZoneOffset.UTC);
  public static final Duration CLAIM_DURATION = Duration.ofSeconds(15);
  public static final TransferClaim SOME_CLAIM = new TransferClaim(CLAIM_DURATION);

  public static final UUID SOME_EXCHANGE_ID = DepositAddressFixtures.SOME_EXCHANGE_ID;
  public static final String SOME_REFERENCE = "sweep-6f1c1b0e";
  public static final String VENUE_ADDRESS = AddressFixtures.OTHER_ETH_ADDRESS;
  public static final String REFUND_ADDRESS = AddressFixtures.SOME_BTC_BECH32_ADDRESS;
  public static final String SOME_VENDOR_TRANSFER_ID = "6b2f9d1e0c8a7b6d5e4f3a2b1c0d9e8f";
  public static final String SOME_SEND_HASH = "0x5e4f3a2b1c0d9e8f7a6b8a3d7a0e5e0c2b8f4c1d9e6b7a5f3c2d1e0f9a8b7c6d";
  public static final CryptoAmount SOME_ETH_FEE = CryptoAmount.of("0.00042", Asset.ETH);
  // Accepted by the vendor, not confirmed yet.
  public static final SentTransfer SOME_SENT = new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
    VENUE_ADDRESS, SOME_ETH_FEE, false);
  // The same send, reported confirmed on chain.
  public static final SentTransfer SOME_CONFIRMED = new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
    VENUE_ADDRESS, SOME_ETH_FEE, true);
  public static final String SOME_CHAIN_FAILURE = "The custody vendor reports the send as failed";
  public static final String SOME_REFUSAL = "The custody vendor refused the send with status 400";

  public static final RequestTransfer SWEEP_REQUEST = requestTransferBuilder().build();

  // A sweep of 0.5 ETH for an Exchange to the Venue; tests change what matters to them.
  public static RequestTransferBuilder requestTransferBuilder() {
    return newRequestTransfer()
      .idempotencyReference(SOME_REFERENCE)
      .purpose(TransferPurpose.SWEEP_TO_VENUE)
      .exchangeId(SOME_EXCHANGE_ID)
      .amount(CryptoAmount.of("0.5", Asset.ETH))
      .destinationAddress(VENUE_ADDRESS);
  }

  // A return of 0.4 ETH of SOME_TRANSFER_ID's deposit to the address, which no Exchange held.
  public static RequestTransfer returnRequest(String depositAddress, String destination) {
    return requestTransferBuilder()
      .idempotencyReference("return-" + DepositFixtures.SOME_TRANSFER_ID)
      .purpose(TransferPurpose.RETURN_DEPOSIT)
      .exchangeId(null)
      .amount(CryptoAmount.of("0.4", Asset.ETH))
      .destinationAddress(destination)
      .depositTransferId(DepositFixtures.SOME_TRANSFER_ID)
      .depositAddress(depositAddress)
      .build();
  }

  // A second return of SOME_TRANSFER_ID's deposit to the address, under its own reference.
  public static RequestTransfer anotherReturnRequest(String depositAddress) {
    return requestTransferBuilder()
      .idempotencyReference("return-again")
      .purpose(TransferPurpose.RETURN_DEPOSIT)
      .exchangeId(null)
      .amount(CryptoAmount.of("0.4", Asset.ETH))
      .destinationAddress(VENUE_ADDRESS)
      .depositTransferId(DepositFixtures.SOME_TRANSFER_ID)
      .depositAddress(depositAddress)
      .build();
  }

  // Recorded at REQUESTED_AT and claimed until 15 s later; compare it ignoring its random IDs.
  public static Transfer newTransfer(RequestTransfer request) {
    return Transfer.createNew(request, REQUEST_CLOCK, CLAIM_DURATION);
  }

  // Recorded, then marked as sent once at REQUESTED_AT by its delivery, which died without settling it.
  public static Transfer attemptedTransfer(RequestTransfer request) {
    return newTransfer(request).recordSendAttempt(REQUEST_CLOCK, CLAIM_DURATION).transfer();
  }

  // Walks the state machine: recorded, then accepted by the vendor at SETTLED_AT.
  public static Transfer acceptedTransfer(RequestTransfer request) {
    return newTransfer(request).report(SOME_SENT, SETTLE_CLOCK).transfer();
  }

  // Walks the state machine: recorded, accepted, then confirmed on chain at CONFIRMED_AT.
  public static Transfer completedTransfer(RequestTransfer request) {
    return acceptedTransfer(request).report(SOME_CONFIRMED, CONFIRM_CLOCK).transfer();
  }

  // Walks the state machine: recorded, accepted, then failed on chain at CONFIRMED_AT.
  public static Transfer failedOnChainTransfer(RequestTransfer request) {
    return acceptedTransfer(request).failOnChain(SOME_CHAIN_FAILURE, CONFIRM_CLOCK).transfer();
  }

  // Walks the state machine: recorded, then refused.
  public static Transfer failedTransfer(RequestTransfer request) {
    return newTransfer(request).fail(SOME_REFUSAL, SETTLE_CLOCK).transfer();
  }

  @Builder(builderMethodName = "newRequestTransfer", builderClassName = "RequestTransferBuilder")
  private static RequestTransfer requestTransfer(String idempotencyReference, TransferPurpose purpose,
    @Nullable UUID exchangeId, CryptoAmount amount, @Nullable String destinationAddress,
    @Nullable String depositTransferId, @Nullable String depositAddress) {
    return new RequestTransfer(idempotencyReference, purpose, exchangeId, amount, destinationAddress,
      depositTransferId, depositAddress);
  }
}

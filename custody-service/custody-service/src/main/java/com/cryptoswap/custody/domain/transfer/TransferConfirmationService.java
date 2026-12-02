package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.transfer.model.core.OutgoingTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Settles transfers from the custody vendor's webhooks about sends out of our wallets (#85): a send
// completes when the vendor reports it confirmed on chain, and fails when it reports it moved no
// coins. The send is matched to its transfer by the dedupe key it was sent under (the vendor's
// sequenceId), else by the vendor transfer ID or hash recorded for it, else by a send it replaced.
// A send that matches nothing is none of ours. Not transactional: the command handler records in
// its own.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferConfirmationService {

  private static final Pattern UUID_TEXT = Pattern.compile(
    "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

  private final TransferRepository transfers;
  private final TransferCommandHandler commandHandler;
  private final Wallet wallet;

  public void receive(OutgoingTransfer send) {
    var matched = match(send);
    if (matched.isEmpty()) {
      log.info("Send out of our wallet matches no transfer vendorTransferId={} sequenceId={}", send.transferId(),
        send.sequenceId());
      return;
    }
    var transfer = matched.get();
    var report = send.report();
    if (report == null) {
      log.info("Transfer send has no transaction hash at the vendor yet transferId={} vendorTransferId={}",
        transfer.publicId(), send.transferId());
      return;
    }
    commandHandler.report(transfer.publicId(), send.transferId(), send.transactionHash(),
      withDestination(transfer, report));
  }

  private Optional<Transfer> match(OutgoingTransfer send) {
    var bySequenceId = publicIdOf(send.sequenceId()).flatMap(transfers::findByPublicId);
    if (bySequenceId.isPresent()) {
      return bySequenceId;
    }
    var byId = transfers.findBySentReference(send.transferId());
    if (byId.isPresent()) {
      return byId;
    }
    var hash = send.transactionHash();
    var byHash = hash == null || hash.isBlank() ? Optional.<Transfer>empty() : transfers.findBySentReference(hash);
    if (byHash.isPresent()) {
      return byHash;
    }
    return send.replaces().stream()
      .map(transfers::findBySentReference)
      .flatMap(Optional::stream)
      .findFirst();
  }

  private static Optional<UUID> publicIdOf(@Nullable String sequenceId) {
    return sequenceId != null && UUID_TEXT.matcher(sequenceId).matches()
      ? Optional.of(UUID.fromString(sequenceId))
      : Optional.empty();
  }

  // The vendor's report of a send does not say where it went: it went to the transfer's
  // destination, or to the holding wallet's address for a move to it.
  private VendorSend withDestination(Transfer transfer, VendorSend report) {
    if (report instanceof VendorSend.Sent sent && sent.transfer().destinationAddress() == null) {
      var destination = transfer.destinationAddress();
      return new VendorSend.Sent(sent.transfer().withDestination(destination != null
        ? destination
        : wallet.holdingAddressOf(transfer.asset())));
    }
    return report;
  }
}

package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.application.config.BitGoProperties.BitGoWallet;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.common.model.Network;
import com.cryptoswap.custody.domain.deposit.model.core.Credit;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.exceptions.SendNotTakenException;
import com.cryptoswap.custody.domain.exceptions.TransferUnconfirmedException;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferOrder;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import com.cryptoswap.custody.domain.wallet.Wallet;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.math.BigInteger;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// Translates between our Wallet interface and BitGo Express; nothing else (ADR-0004).
// Every failure is logged at ERROR (ADR-0019): a 4xx refuses our own configuration and is
// logged with BitGo's answer; a 5xx, a timeout or an unreachable BitGo means it is unavailable,
// and an answer that cannot be read means it is broken. No log names the access token.
@Slf4j
@Component
@RequiredArgsConstructor
public class BitGoWalletAdapter implements Wallet {

  static final String ADDRESS_LABEL = "crypto-swap deposit address";
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int I_AM_A_TEAPOT = 418;
  static final String RECEIVE = "receive";
  // A transfer on its way or confirmed; failed, removed, replaced, rejected and unsigned ones are not.
  static final Set<String> LIVE_STATES = Set.of("unconfirmed", "confirmed");
  // Sends BitGo reports in these states did not move coins: rejected (its approval was refused, so
  // it was never signed), failed (it could not be broadcast) and removed (dropped from the mempool
  // without being mined). They are reported as nothing sent.
  static final Set<String> DEAD_STATES = Set.of("rejected", "failed", "removed");
  // A send BitGo replaced by another transaction (a fee bump) moves coins under another hash, which
  // only an operator can match to the request; it stays in flight (#85).
  static final String REPLACED = "replaced";
  static final String REFUSED_SEND = "The custody vendor refused the send with status %d";
  static final String REFUSED_SEND_NAMED = "The custody vendor refused the send with status %d (%s)";
  static final String DEAD_SEND = "The custody vendor reports the send as %s";
  // A refusal of the request itself (400, 422 such as insufficient funds) means nothing was sent.
  // Any other 4xx refuses our configuration (401, 403, 404, ADR-0019) or does not say whether the
  // send went out (408, 409), so it is left for an operator.
  static final Set<Integer> REQUEST_REFUSALS = Set.of(400, 422);
  // BitGo's error code: a short token, never its free-text message.
  private static final Pattern ERROR_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_.-]{0,63}");
  // An error code that names the sequenceId: BitGo refusing a second send under one it holds. The
  // exact code is not documented (#47), so any code naming a sequence or a duplicate counts.
  private static final Pattern DUPLICATE_KEY = Pattern.compile("(?i).*(sequence|duplicate).*");
  static final String UNNAMED_APPROVAL = "unnamed";
  private static final int NOT_FOUND = 404;
  private static final int BYTES_PER_KB = 1000;

  private final BitGoFeignClient client;
  private final BitGoProperties properties;
  private final BitGoWebhookReader webhookReader;
  private final ObjectMapper objectMapper;

  @Override
  public String issueDepositAddress(Asset asset) {
    var wallet = walletOf(asset);
    BitGoAddressResponse response;
    try {
      response = client.createAddress(wallet.coin(), wallet.walletId(), new BitGoCreateAddressRequest(ADDRESS_LABEL));
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to issue an address asset={} coin={} status={}", asset, wallet.coin(), e.status());
        throw WalletServerException.whileIssuingAddress(asset, e);
      }
      if (isRefusal(e)) {
        log.error("BitGo refused to issue an address asset={} coin={} status={} answer={}", asset, wallet.coin(),
          e.status(), e.contentUTF8());
        throw WalletClientException.whileIssuingAddress(asset, e);
      }
      log.error("BitGo sent an unreadable answer to an address request asset={} coin={} status={}", asset,
        wallet.coin(), e.status());
      throw WalletResponseException.unreadableAnswer("an issue for " + asset, e);
    }
    var address = response == null ? null : response.address();
    if (address == null || address.isBlank()) {
      log.error("BitGo answered an address request without an address asset={} coin={}", asset, wallet.coin());
      throw WalletResponseException.unexpectedResponse("no address for " + asset);
    }
    return address;
  }

  @Override
  public boolean isValidAddress(Asset asset, String address) {
    var coin = walletOf(asset).coin();
    BitGoVerifyAddressResponse response;
    try {
      response = client.verifyAddress(coin, new BitGoVerifyAddressRequest(address));
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to verify an address asset={} coin={} status={}", asset, coin, e.status());
        throw WalletServerException.whileVerifyingAddress(asset, e);
      }
      if (isRefusal(e)) {
        log.error("BitGo refused to verify an address asset={} coin={} status={} answer={}", asset, coin, e.status(),
          e.contentUTF8());
        throw WalletClientException.whileVerifyingAddress(asset, e);
      }
      log.error("BitGo sent an unreadable answer to an address check asset={} coin={} status={}", asset, coin,
        e.status());
      throw WalletResponseException.unreadableAnswer("a check for " + asset, e);
    }
    var valid = response == null ? null : response.isValid();
    if (valid == null) {
      log.error("BitGo answered an address check without isValid asset={} coin={}", asset, coin);
      throw WalletResponseException.unexpectedResponse("no isValid for " + asset);
    }
    return valid;
  }

  @Override
  public Optional<TransferNotice> readTransferNotice(byte[] body, @Nullable String signature) {
    return webhookReader.read(body, signature);
  }

  // The fetch is built from our configuration for the notice's Asset and its validated transfer
  // ID. The credits are the entries for addresses of that wallet that gain value, in the Asset
  // whose BitGo coin the transfer is in: USDC sent to an address handed out for USDT is USDC.
  @Override
  public IncomingTransfer fetchTransfer(TransferNotice notice) {
    var asset = notice.asset();
    var wallet = walletOf(asset);
    var coin = wallet.transferCoinOrCoin();
    BitGoTransferResponse response;
    try {
      response = client.getTransfer(coin, wallet.walletId(), notice.transferId());
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to report a transfer asset={} coin={} transferId={} status={}", asset, coin,
          notice.transferId(), e.status());
        throw WalletServerException.whileFetchingTransfer(asset, e);
      }
      if (isRefusal(e)) {
        log.error("BitGo refused to report a transfer asset={} coin={} transferId={} status={} answer={}", asset,
          coin, notice.transferId(), e.status(), e.contentUTF8());
        throw WalletClientException.whileFetchingTransfer(asset, e);
      }
      log.error("BitGo sent an unreadable answer to a transfer request asset={} coin={} transferId={} status={}",
        asset, coin, notice.transferId(), e.status());
      throw WalletResponseException.unreadableAnswer("a transfer of " + asset, e);
    }
    if (response == null) {
      throw broken(notice, "no transfer");
    }
    return toIncomingTransfer(notice, wallet, response);
  }

  // A send from the order's wallet under its dedupe key, as BitGo's sequenceId. The Asset's
  // transfer coin names it (usdt for USDT), and the amount travels in base units.
  @Override
  public VendorSend send(TransferOrder order) {
    var asset = order.amount().asset();
    var wallet = walletOf(asset);
    var source = sourceOf(wallet, order.source());
    var coin = wallet.transferCoinOrCoin();
    var destination = destinationOf(order);
    var request = new BitGoSendCoinsRequest(destination, baseUnitsOf(order.amount()).toString(),
      source.walletPassphrase(), order.dedupeKey());
    BitGoSendCoinsResponse response;
    try {
      response = client.sendCoins(coin, source.walletId(), request);
    } catch (FeignException e) {
      if (isNotTaken(e)) {
        log.error("BitGo did not take a send asset={} coin={} sequenceId={} status={}", asset, coin,
          order.dedupeKey(), e.status());
        throw SendNotTakenException.of(asset, e);
      }
      if (isUnavailable(e)) {
        log.error("BitGo failed to send asset={} coin={} sequenceId={} status={}", asset, coin, order.dedupeKey(),
          e.status());
        throw WalletServerException.whileSending(asset, e);
      }
      if (REQUEST_REFUSALS.contains(e.status())) {
        log.error("BitGo refused a send asset={} coin={} sequenceId={} status={} answer={}", asset, coin,
          order.dedupeKey(), e.status(), e.contentUTF8());
        return refusalOf(e);
      }
      if (isRefusal(e)) {
        log.error("BitGo answered a send with a status that does not say it was not sent asset={} coin={} "
          + "sequenceId={} status={} answer={}", asset, coin, order.dedupeKey(), e.status(), e.contentUTF8());
        throw TransferUnconfirmedException.of(order.dedupeKey(), "the send was answered with status " + e.status());
      }
      // A send whose answer cannot be read may have gone out: it is unconfirmed, not failed.
      log.error("BitGo sent an unreadable answer to a send asset={} coin={} sequenceId={} status={}", asset, coin,
        order.dedupeKey(), e.status());
      throw TransferUnconfirmedException.of(order.dedupeKey(), "an unreadable answer to the send");
    }
    var pending = response == null ? null : response.pendingApproval();
    if (response != null && response.transfer() == null && pending != null) {
      var approvalId = pending.id();
      log.error("BitGo holds a send for an approval asset={} coin={} sequenceId={} approvalId={}", asset, coin,
        order.dedupeKey(), approvalId);
      return new VendorSend.AwaitingApproval(approvalId == null || approvalId.isBlank()
        ? UNNAMED_APPROVAL
        : approvalId);
    }
    if (response == null || response.transfer() == null) {
      log.error("BitGo answered a send without its transfer asset={} coin={} sequenceId={}", asset, coin,
        order.dedupeKey());
      throw TransferUnconfirmedException.of(order.dedupeKey(), "no transfer in the answer to the send");
    }
    var transfer = response.transfer();
    return answerOf(order, asset, transfer, transfer.txid() != null ? transfer.txid() : response.txid());
  }

  // The send BitGo holds under the order's dedupe key; empty when it has none (404).
  @Override
  public Optional<VendorSend> findSent(TransferOrder order) {
    var asset = order.amount().asset();
    var wallet = walletOf(asset);
    var source = sourceOf(wallet, order.source());
    var coin = wallet.transferCoinOrCoin();
    BitGoTransferResponse transfer;
    try {
      transfer = client.getTransferBySequenceId(coin, source.walletId(), order.dedupeKey());
    } catch (FeignException e) {
      if (e.status() == NOT_FOUND) {
        return Optional.empty();
      }
      if (isUnavailable(e)) {
        log.error("BitGo failed to report a send asset={} coin={} sequenceId={} status={}", asset, coin,
          order.dedupeKey(), e.status());
        throw WalletServerException.whileFetchingTransfer(asset, e);
      }
      log.error("BitGo could not report a send asset={} coin={} sequenceId={} status={}", asset, coin,
        order.dedupeKey(), e.status());
      throw TransferUnconfirmedException.of(order.dedupeKey(), "the send could not be looked up");
    }
    if (transfer == null) {
      throw TransferUnconfirmedException.of(order.dedupeKey(), "no transfer in the answer to the look-up");
    }
    return Optional.of(answerOf(order, asset, transfer, transfer.txid()));
  }

  // Bitcoin: the rate per kB for feeEstimateSize bytes, rounded up to a satoshi. Ethereum: the gas
  // price (the fee for gasLimitEstimate gas, divided by it) for feeEstimateSize gas, in wei. Asked of
  // the wallet's coin, whose fee an ERC-20 transfer pays too.
  @Override
  public CryptoAmount estimateNetworkFee(Asset asset) {
    var wallet = walletOf(asset);
    var coin = wallet.coin();
    BitGoFeeEstimateResponse response;
    try {
      response = client.getFeeEstimate(coin);
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to estimate a fee asset={} coin={} status={}", asset, coin, e.status());
        throw WalletServerException.whileEstimatingFee(asset, e);
      }
      if (isRefusal(e)) {
        log.error("BitGo refused to estimate a fee asset={} coin={} status={} answer={}", asset, coin, e.status(),
          e.contentUTF8());
        throw WalletClientException.whileEstimatingFee(asset, e);
      }
      log.error("BitGo sent an unreadable answer to a fee estimate asset={} coin={} status={}", asset, coin,
        e.status());
      throw WalletResponseException.unreadableAnswer("a fee estimate for " + asset, e);
    }
    var size = BigInteger.valueOf(wallet.feeEstimateSize());
    var feeAsset = asset.feeAsset();
    var fee = switch (asset.network()) {
      case BITCOIN -> {
        var perKb = response == null ? null : response.feePerKb();
        if (perKb == null || perKb.signum() < 0) {
          throw brokenEstimate(asset, "no feePerKb");
        }
        yield ceilDivide(perKb.multiply(size), BigInteger.valueOf(BYTES_PER_KB));
      }
      case ETHEREUM -> {
        var total = response == null ? null : response.feeEstimate();
        var gas = response == null ? null : response.gasLimitEstimate();
        if (total == null || gas == null || total.signum() < 0 || gas.signum() <= 0) {
          throw brokenEstimate(asset, "no feeEstimate and gasLimitEstimate");
        }
        yield ceilDivide(total, gas).multiply(size);
      }
    };
    return CryptoAmount.ofBaseUnits(fee, feeAsset);
  }

  // A send in a dead state is refused; a replaced one is left for an operator; any other is sent once
  // BitGo names its transfer and hash.
  private VendorSend answerOf(TransferOrder order, Asset asset, BitGoTransferResponse transfer,
    @Nullable String txid) {
    var state = transfer.state();
    if (state != null && DEAD_STATES.contains(state)) {
      log.error("BitGo reports a send that did not go out asset={} sequenceId={} state={}", asset,
        order.dedupeKey(), state);
      return new VendorSend.MovedNoCoins(DEAD_SEND.formatted(state));
    }
    if (REPLACED.equals(state)) {
      log.error("BitGo reports a send replaced by another transaction asset={} sequenceId={} transferId={}", asset,
        order.dedupeKey(), transfer.id());
      throw TransferUnconfirmedException.of(order.dedupeKey(), "BitGo reports the send as replaced");
    }
    var vendorTransferId = transfer.id();
    if (vendorTransferId == null || vendorTransferId.isBlank() || txid == null || txid.isBlank()) {
      log.error("BitGo has not confirmed a send with its transfer ID and hash asset={} sequenceId={} state={}",
        asset, order.dedupeKey(), transfer.state());
      throw TransferUnconfirmedException.of(order.dedupeKey(), "no transfer ID or transaction hash yet");
    }
    return new VendorSend.Sent(new SentTransfer(vendorTransferId, txid, destinationOf(order),
      feeOf(order, asset, transfer)));
  }

  // The address a send of the order goes to: its own, or the holding wallet's for a move to it.
  private String destinationOf(TransferOrder order) {
    var destination = order.destinationAddress();
    return destination != null ? destination : walletOf(order.amount().asset()).holding().address();
  }

  // The refusal with its status and BitGo's error code. A code naming the sequenceId, or none we
  // can read, may be BitGo refusing a second send under a sequenceId it holds.
  private VendorSend refusalOf(FeignException e) {
    var name = errorNameOf(e);
    if (name == null) {
      return new VendorSend.RefusedUnderItsKey(REFUSED_SEND.formatted(e.status()));
    }
    var reason = REFUSED_SEND_NAMED.formatted(e.status(), name);
    return DUPLICATE_KEY.matcher(name).matches()
      ? new VendorSend.RefusedUnderItsKey(reason)
      : new VendorSend.Refused(reason);
  }

  private @Nullable String errorNameOf(FeignException e) {
    try {
      var name = objectMapper.readValue(e.contentUTF8(), BitGoErrorResponse.class).name();
      return name != null && ERROR_NAME.matcher(name).matches() ? name : null;
    } catch (JacksonException unreadable) {
      log.debug("BitGo refusal has no readable error code status={}", e.status(), unreadable);
      return null;
    }
  }

  // BitGo did not take the request: it could not be connected to, or it limited or banned us
  // before reading it. A timeout or a reset after connecting does not count: the send may have
  // been read.
  static boolean isNotTaken(FeignException e) {
    var status = e.status();
    if (status == TOO_MANY_REQUESTS || status == I_AM_A_TEAPOT) {
      return true;
    }
    return status <= 0 && (e.getCause() instanceof ConnectException || e.getCause() instanceof UnknownHostException
      || e.getCause() instanceof NoRouteToHostException);
  }

  // The fee BitGo reports, in base units of the Asset the fee is paid in; none when it reports
  // none, since the coins have moved either way.
  private static @Nullable CryptoAmount feeOf(TransferOrder order, Asset asset, BitGoTransferResponse transfer) {
    var feeString = transfer.feeString();
    try {
      if (feeString != null) {
        var fee = new BigInteger(feeString);
        if (fee.signum() >= 0) {
          return CryptoAmount.ofBaseUnits(fee, asset.feeAsset());
        }
      }
    } catch (NumberFormatException e) {
      log.debug("BitGo fee is not a whole number sequenceId={}", order.dedupeKey(), e);
    }
    log.warn("BitGo reported no usable fee for a send asset={} sequenceId={} feeString={}", asset,
      order.dedupeKey(), feeString);
    return null;
  }

  private static BigInteger baseUnitsOf(CryptoAmount amount) {
    return amount.value().movePointRight(amount.asset().decimals()).toBigIntegerExact();
  }

  private static BigInteger ceilDivide(BigInteger dividend, BigInteger divisor) {
    var quotient = dividend.divideAndRemainder(divisor);
    return quotient[1].signum() == 0 ? quotient[0] : quotient[0].add(BigInteger.ONE);
  }

  private static WalletResponseException brokenEstimate(Asset asset, String reason) {
    log.error("BitGo answered a fee estimate with {} asset={}", reason, asset);
    return WalletResponseException.unexpectedResponse(reason + " in the fee estimate for " + asset);
  }

  private static SendingWallet sourceOf(BitGoWallet wallet, WalletSource source) {
    return switch (source) {
      case DEPOSITS -> new SendingWallet(wallet.walletId(), wallet.walletPassphrase());
      case HOLDING -> new SendingWallet(wallet.holding().walletId(), wallet.holding().walletPassphrase());
    };
  }

  // The wallet a send leaves from and the passphrase that unlocks it.
  private record SendingWallet(String walletId, String walletPassphrase) {

    @Override
    public String toString() {
      return "SendingWallet[walletId=%s]".formatted(walletId);
    }
  }

  private IncomingTransfer toIncomingTransfer(TransferNotice notice, BitGoWallet wallet,
    BitGoTransferResponse response) {
    var transferId = notice.transferId();
    if (!transferId.equals(response.id())) {
      throw broken(notice, "another transfer's ID");
    }
    var incoming = RECEIVE.equals(response.type());
    var live = response.state() != null && LIVE_STATES.contains(response.state());
    if (!incoming || !live) {
      // Not a deposit: nothing of it is published, so a send or a failed transfer that lacks a
      // hash or a confirmation count is acknowledged rather than refused.
      log.info("BitGo transfer is not a deposit transferId={} type={} state={}", transferId, response.type(),
        response.state());
      return new IncomingTransfer(transferId, Objects.requireNonNullElse(response.txid(), ""),
        Math.max(0, Objects.requireNonNullElse(response.confirmations(), 0)), incoming, live, List.of());
    }
    var txid = response.txid();
    if (txid == null || txid.isBlank()) {
      throw broken(notice, "no transaction hash");
    }
    var confirmations = response.confirmations();
    if (confirmations == null || confirmations < 0) {
      throw broken(notice, "no confirmations");
    }
    var received = assetOfTransferCoin(wallet.walletId(), response.coin());
    if (received.isEmpty()) {
      log.error("BitGo reported a transfer in a coin no Asset uses; nothing is published transferId={} coin={} "
        + "walletId={}", transferId, response.coin(), wallet.walletId());
      return new IncomingTransfer(transferId, txid, confirmations, incoming, live, List.of());
    }
    return new IncomingTransfer(transferId, txid, confirmations, incoming, live,
      creditsOf(notice, wallet.walletId(), received.get(), response.entries()));
  }

  // Entries for the same address are added up, so a transaction that pays one address twice is
  // one credit of the whole amount.
  private List<Credit> creditsOf(TransferNotice notice, String walletId, Asset asset,
    @Nullable List<BitGoTransferResponse.Entry> entries) {
    var perAddress = new LinkedHashMap<String, BigInteger>();
    var spelling = new HashMap<String, String>();
    for (var entry : entries == null ? List.<BitGoTransferResponse.Entry>of() : entries) {
      if (!walletId.equals(entry.wallet())) {
        continue;
      }
      var address = entry.address();
      var value = baseUnits(notice, entry.valueString());
      if (address == null || address.isBlank()) {
        throw broken(notice, "an entry without an address");
      }
      perAddress.merge(keyOf(asset, address), value, BigInteger::add);
      spelling.putIfAbsent(keyOf(asset, address), address);
    }
    return perAddress.entrySet().stream()
      .filter(credited -> credited.getValue().signum() > 0)
      .map(credited -> new Credit(spelling.getOrDefault(credited.getKey(), credited.getKey()),
        CryptoAmount.ofBaseUnits(credited.getValue(), asset)))
      .toList();
  }

  // Ethereum addresses are the same in any letter case; Bitcoin's base58 addresses are not.
  private static String keyOf(Asset asset, String address) {
    return asset.network() == Network.ETHEREUM ? address.toLowerCase(Locale.ROOT) : address;
  }

  // A whole number of the Asset's smallest unit, as BitGo's valueString always is.
  private BigInteger baseUnits(TransferNotice notice, @Nullable String valueString) {
    if (valueString == null) {
      throw broken(notice, "an entry without a value");
    }
    try {
      return new BigInteger(valueString);
    } catch (NumberFormatException e) {
      throw broken(notice, "an entry whose value is not a whole number of base units");
    }
  }

  private Optional<Asset> assetOfTransferCoin(String walletId, @Nullable String coin) {
    return properties.wallets().entrySet().stream()
      .filter(entry -> entry.getValue().walletId().equals(walletId)
        && entry.getValue().transferCoinOrCoin().equals(coin))
      .map(Map.Entry::getKey)
      .findFirst();
  }

  private static WalletResponseException broken(TransferNotice notice, String reason) {
    log.error("BitGo answered a transfer request with {} asset={} transferId={}", reason, notice.asset(),
      notice.transferId());
    return WalletResponseException.unexpectedResponse(reason + " for transfer " + notice.transferId());
  }

  // ADR-0019: BitGo is unavailable when no answer arrived (a timeout or I/O failure, status 0 or
  // less), it answered 5xx, or it limited or banned us (429, 418). The status decides, not the
  // exception type: Feign makes any answer with Retry-After a RetryableException, a 401 included.
  private static boolean isUnavailable(FeignException e) {
    var status = e.status();
    return status <= 0 || status >= 500 || status == TOO_MANY_REQUESTS || status == I_AM_A_TEAPOT;
  }

  // Any other 4xx refuses a request built from our configuration.
  private static boolean isRefusal(FeignException e) {
    return e.status() >= 400 && e.status() < 500;
  }

  private BitGoWallet walletOf(Asset asset) {
    var wallet = properties.wallets().get(asset);
    if (wallet == null) {
      throw new IllegalStateException("No BitGo wallet is configured for " + asset);
    }
    return wallet;
  }
}

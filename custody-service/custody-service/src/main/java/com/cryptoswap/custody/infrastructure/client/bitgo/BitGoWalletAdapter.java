package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.application.config.BitGoProperties.BitGoWallet;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.common.model.Network;
import com.cryptoswap.custody.domain.deposit.model.core.Credit;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook.Condition;
import com.cryptoswap.custody.domain.wallet.model.core.WalletAccount;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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
  static final String TRANSFER = "transfer";
  static final String ACTIVE = "active";
  static final String WEBHOOK_LABEL = "crypto-swap transfers";

  private final BitGoFeignClient client;
  private final BitGoProperties properties;
  private final BitGoWebhookReader webhookReader;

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

  @Override
  public WalletAccount accountOf(Asset asset) {
    var wallet = walletOf(asset);
    return new WalletAccount(wallet.coin(), wallet.walletId());
  }

  // Ours: a transfer webhook calling our route, its URL compared as an address (WebhookUrls). A
  // webhook without a type or URL cannot be ours; an empty entry, or one of ours without an id,
  // which could not be removed, is skipped with a warning. A webhook that is not active is
  // suspended (BitGo lists only active and suspended).
  @Override
  public List<TransferWebhook> transferWebhooks(WalletAccount account) {
    var needsTokens = holdsTokens(account);
    BitGoWebhooksResponse response;
    try {
      response = client.listWebhooks(account.coin(), account.walletId(), needsTokens ? Boolean.TRUE : null);
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to list webhooks coin={} walletId={} status={}", account.coin(), account.walletId(),
          e.status());
        throw WalletServerException.whileListingWebhooks(account.walletId(), e);
      }
      if (isRefusal(e)) {
        log.error("BitGo refused to list webhooks coin={} walletId={} status={} answer={}", account.coin(),
          account.walletId(), e.status(), e.contentUTF8());
        throw WalletClientException.whileListingWebhooks(account.walletId(), e);
      }
      log.error("BitGo sent an unreadable answer to a webhook listing coin={} walletId={} status={}", account.coin(),
        account.walletId(), e.status());
      throw WalletResponseException.unreadableAnswer("a webhook listing of wallet " + account.walletId(), e);
    }
    var webhooks = response == null ? null : response.webhooks();
    if (webhooks == null) {
      log.error("BitGo answered a webhook listing without webhooks coin={} walletId={}", account.coin(),
        account.walletId());
      throw WalletResponseException.unexpectedResponse("no webhooks for wallet " + account.walletId());
    }
    var url = properties.transferWebhookUrl();
    var ours = new ArrayList<TransferWebhook>();
    for (var webhook : webhooks) {
      if (webhook == null) {
        log.warn("BitGo listed an empty webhook; it is skipped coin={} walletId={}", account.coin(),
          account.walletId());
        continue;
      }
      var listedUrl = webhook.url();
      if (!TRANSFER.equals(webhook.type()) || listedUrl == null || !WebhookUrls.sameAddress(listedUrl, url)) {
        continue;
      }
      var id = webhook.id();
      if (id == null || id.isBlank()) {
        log.warn("BitGo listed one of our transfer webhooks without an id; it is skipped coin={} walletId={} "
          + "confirmations={}", account.coin(), account.walletId(), webhook.numConfirmations());
        continue;
      }
      ours.add(new TransferWebhook(id, listedUrl, Objects.requireNonNullElse(webhook.numConfirmations(), 0),
        conditionOf(webhook, needsTokens)));
    }
    return List.copyOf(ours);
  }

  private static Condition conditionOf(BitGoWebhooksResponse.Webhook webhook, boolean needsTokens) {
    if (!ACTIVE.equals(webhook.state())) {
      return Condition.SUSPENDED;
    }
    return needsTokens && !Boolean.TRUE.equals(webhook.allToken()) ? Condition.MISSING_TOKENS : Condition.USABLE;
  }

  @Override
  public void addTransferWebhook(WalletAccount account, int confirmations) {
    var request = new BitGoAddWebhookRequest(TRANSFER, properties.transferWebhookUrl(), confirmations,
      holdsTokens(account), WEBHOOK_LABEL);
    try {
      client.addWebhook(account.coin(), account.walletId(), request);
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to add a webhook coin={} walletId={} confirmations={} status={}", account.coin(),
          account.walletId(), confirmations, e.status());
        throw WalletServerException.whileAddingWebhook(account.walletId(), e);
      }
      if (isRefusal(e)) {
        log.error("BitGo refused to add a webhook coin={} walletId={} confirmations={} status={} answer={}",
          account.coin(), account.walletId(), confirmations, e.status(), e.contentUTF8());
        throw WalletClientException.whileAddingWebhook(account.walletId(), e);
      }
      log.error("BitGo sent an unreadable answer to a new webhook coin={} walletId={} confirmations={} status={}",
        account.coin(), account.walletId(), confirmations, e.status());
      throw WalletResponseException.unreadableAnswer("a new webhook of wallet " + account.walletId(), e);
    }
  }

  @Override
  public void removeTransferWebhook(WalletAccount account, TransferWebhook webhook) {
    try {
      client.removeWebhook(account.coin(), account.walletId(),
        new BitGoRemoveWebhookRequest(TRANSFER, webhook.url(), webhook.id()));
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to remove a webhook coin={} walletId={} webhookId={} status={}", account.coin(),
          account.walletId(), webhook.id(), e.status());
        throw WalletServerException.whileRemovingWebhook(account.walletId(), e);
      }
      if (isRefusal(e)) {
        log.error("BitGo refused to remove a webhook coin={} walletId={} webhookId={} status={} answer={}",
          account.coin(), account.walletId(), webhook.id(), e.status(), e.contentUTF8());
        throw WalletClientException.whileRemovingWebhook(account.walletId(), e);
      }
      log.error("BitGo sent an unreadable answer to a webhook removal coin={} walletId={} webhookId={} status={}",
        account.coin(), account.walletId(), webhook.id(), e.status());
      throw WalletResponseException.unreadableAnswer("a webhook removal of wallet " + account.walletId(), e);
    }
  }

  // A wallet that holds an ERC-20 token Asset: its webhooks must fire for token transfers too.
  private boolean holdsTokens(WalletAccount account) {
    return properties.wallets().values().stream()
      .anyMatch(wallet -> wallet.walletId().equals(account.walletId()) && wallet.coin().equals(account.coin())
        && !wallet.transferCoinOrCoin().equals(wallet.coin()));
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

package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.exceptions.InvalidWebhookException;
import com.cryptoswap.custody.domain.exceptions.WebhookSignatureException;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// Reads a BitGo webhook (ADR-0012). BitGo signs each notification with the webhook's secret:
// X-Signature-SHA256 is the hex HMAC-SHA256 of the raw body. The signature is checked over the
// bytes as they arrived, before the body is parsed, and compared in constant time. A signed
// body then only names a transfer: its wallet and coin must be those of one of our Assets, in the
// wallet of its Deposit Addresses or in its holding wallet, and the fetch is built from our
// configuration, never from the body's text.
@Slf4j
@Component
class BitGoWebhookReader {

  static final String TRANSFER_TYPE = "transfer";
  private static final String HMAC = "HmacSHA256";
  private static final Pattern TRANSFER_ID = Pattern.compile("[0-9a-f]{32}");

  private final BitGoProperties properties;
  private final ObjectMapper objectMapper;
  private final SecretKeySpec key;

  BitGoWebhookReader(BitGoProperties properties, ObjectMapper objectMapper) {
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.key = new SecretKeySpec(properties.webhookSecret().getBytes(StandardCharsets.UTF_8), HMAC);
  }

  Optional<TransferNotice> read(byte[] body, @Nullable String signature) {
    verify(body, signature);
    var notification = parse(body);
    if (!TRANSFER_TYPE.equals(notification.type())) {
      log.info("BitGo webhook ignored: not a transfer type={}", notification.type());
      return Optional.empty();
    }
    var wallet = required(notification.wallet(), "wallet");
    if (!isOurWallet(wallet)) {
      log.warn("BitGo webhook ignored: not one of our wallets wallet={} coin={}", wallet, notification.coin());
      return Optional.empty();
    }
    var coin = required(notification.coin(), "coin");
    var source = sourceOf(wallet);
    var asset = assetOf(wallet, source, coin);
    if (asset.isEmpty()) {
      // Coins we hold for someone but cannot express as an Asset: an operator must handle them.
      log.error("BitGo reported a transfer into our wallet in a coin no Asset uses; nothing is published wallet={} "
        + "coin={} transfer={}", wallet, coin, notification.transfer());
      return Optional.empty();
    }
    var transferId = required(notification.transfer(), "transfer");
    if (!TRANSFER_ID.matcher(transferId).matches()) {
      throw InvalidWebhookException.malformedTransferId();
    }
    return Optional.of(new TransferNotice(asset.get(), transferId, source));
  }

  private void verify(byte[] body, @Nullable String signature) {
    if (signature == null || signature.isBlank()) {
      throw WebhookSignatureException.missing();
    }
    var expected = HexFormat.of().formatHex(hmacOf(body)).getBytes(StandardCharsets.US_ASCII);
    var given = signature.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
    if (!MessageDigest.isEqual(expected, given)) {
      throw WebhookSignatureException.invalid();
    }
  }

  private byte[] hmacOf(byte[] body) {
    try {
      var mac = Mac.getInstance(HMAC);
      mac.init(key);
      return mac.doFinal(body);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HmacSHA256 is not available", e);
    }
  }

  private BitGoWebhookNotification parse(byte[] body) {
    try {
      var notification = objectMapper.readValue(body, BitGoWebhookNotification.class);
      if (notification == null) {
        throw InvalidWebhookException.missingField("body");
      }
      return notification;
    } catch (JacksonException e) {
      throw InvalidWebhookException.unreadable(e);
    }
  }

  private boolean isOurWallet(String wallet) {
    return properties.wallets().values().stream().anyMatch(configured -> configured.walletId().equals(wallet)
      || configured.holding().walletId().equals(wallet));
  }

  // A wallet that holds Deposit Addresses is never also taken for a holding wallet.
  private WalletSource sourceOf(String wallet) {
    return properties.wallets().values().stream().anyMatch(configured -> configured.walletId().equals(wallet))
      ? WalletSource.DEPOSITS
      : WalletSource.HOLDING;
  }

  private Optional<Asset> assetOf(String wallet, WalletSource source, String coin) {
    return properties.wallets().entrySet().stream()
      .filter(entry -> walletIdOf(entry.getValue(), source).equals(wallet)
        && entry.getValue().transferCoinOrCoin().equals(coin))
      .map(Map.Entry::getKey)
      .findFirst();
  }

  private static String walletIdOf(BitGoProperties.BitGoWallet configured, WalletSource source) {
    return switch (source) {
      case DEPOSITS -> configured.walletId();
      case HOLDING -> configured.holding().walletId();
    };
  }

  private static String required(@Nullable String value, String field) {
    if (value == null || value.isBlank()) {
      throw InvalidWebhookException.missingField(field);
    }
    return value;
  }
}

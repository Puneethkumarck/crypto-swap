package com.cryptoswap.custody.infrastructure.client.bitgo;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

// Compares webhook URLs as the same address, however BitGo spells them back: surrounding blanks
// trimmed, the scheme and host in lower case, the scheme's default port left out. The path and
// query are compared as they are.
final class WebhookUrls {

  private static final int HTTP_PORT = 80;
  private static final int HTTPS_PORT = 443;

  private WebhookUrls() {
  }

  // Empty for a URL without a scheme or host, or one that cannot be read.
  static Optional<String> normalise(@Nullable String url) {
    if (url == null) {
      return Optional.empty();
    }
    URI uri;
    try {
      uri = new URI(url.trim());
    } catch (URISyntaxException e) {
      return Optional.empty();
    }
    var scheme = uri.getScheme();
    var host = uri.getHost();
    if (scheme == null || host == null) {
      return Optional.empty();
    }
    scheme = scheme.toLowerCase(Locale.ROOT);
    var port = uri.getPort() == defaultPort(scheme) ? -1 : uri.getPort();
    var userInfo = uri.getRawUserInfo();
    var path = uri.getRawPath();
    var query = uri.getRawQuery();
    return Optional.of(scheme + "://" + (userInfo == null ? "" : userInfo + "@") + host.toLowerCase(Locale.ROOT)
      + (port == -1 ? "" : ":" + port) + (path == null ? "" : path) + (query == null ? "" : "?" + query));
  }

  static boolean sameAddress(@Nullable String url, String other) {
    var normalised = normalise(url);
    return normalised.isPresent() && normalised.equals(normalise(other));
  }

  private static int defaultPort(String scheme) {
    return switch (scheme) {
      case "http" -> HTTP_PORT;
      case "https" -> HTTPS_PORT;
      default -> -1;
    };
  }
}

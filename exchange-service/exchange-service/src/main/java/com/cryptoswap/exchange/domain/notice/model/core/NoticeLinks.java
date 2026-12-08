package com.cryptoswap.exchange.domain.notice.model.core;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import java.net.URI;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record NoticeLinks(URI websiteUrl) {

  private static final Set<String> SCHEMES = Set.of("http", "https");

  public NoticeLinks {
    Objects.requireNonNull(websiteUrl, "websiteUrl");
    var scheme = websiteUrl.getScheme();
    if (scheme == null || !SCHEMES.contains(scheme) || websiteUrl.getHost() == null) {
      throw new IllegalArgumentException("The website URL must be an absolute http or https URL, got " + websiteUrl);
    }
    var path = websiteUrl.getRawPath();
    if ((path != null && !path.isEmpty() && !path.equals("/")) || websiteUrl.getRawQuery() != null
      || websiteUrl.getRawFragment() != null) {
      throw new IllegalArgumentException("The website URL must have no path, query or fragment, got " + websiteUrl);
    }
  }

  public String statusPage(UUID exchangeId) {
    return origin() + "/exchanges/" + exchangeId;
  }

  public String actionLink(UUID exchangeId, ActionToken token) {
    return statusPage(exchangeId) + "#secret=" + token.value();
  }

  private String origin() {
    var text = websiteUrl.toString();
    return text.endsWith("/") ? text.substring(0, text.length() - 1) : text;
  }
}

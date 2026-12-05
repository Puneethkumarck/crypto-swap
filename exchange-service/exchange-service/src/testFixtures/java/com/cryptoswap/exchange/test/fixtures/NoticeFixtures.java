package com.cryptoswap.exchange.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeLinks;
import lombok.NoArgsConstructor;
import java.net.URI;

// The Notifier's links on the test profiles' website origin, and two action tokens of the shape the website's secret
// has (#41).
@NoArgsConstructor(access = PRIVATE)
public final class NoticeFixtures {

  public static final String SOME_WEBSITE_URL = "https://crypto-swap.test";
  public static final NoticeLinks SOME_NOTICE_LINKS = new NoticeLinks(URI.create(SOME_WEBSITE_URL));
  public static final ActionToken SOME_ACTION_TOKEN = new ActionToken("tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
  public static final ActionToken OTHER_ACTION_TOKEN = new ActionToken("tokn-BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB");
}

package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.notice.model.core.Email;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeLinks;
import lombok.RequiredArgsConstructor;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// Writes the plain text email of a notice (#41): what the Exchange needs, the figures of this Exchange from its record
// and the link to its status page, with the action token in the link of a notice that asks for an answer. No figure
// that is configuration is stated (the threshold, the answer timeout), since an operator can change it. The deadline is
// written to the minute, in UTC, never later than the real one.
@Component
@RequiredArgsConstructor
public class NoticeComposer {

  private static final DateTimeFormatter DEADLINE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
    .withZone(ZoneOffset.UTC);
  private static final String ONLY_NOTICES = "We use this email address only for notices about this Exchange.";
  private static final String KEEP_PRIVATE = "Keep this link private: anyone who has it can act on your Exchange. It "
    + "works for a limited time; after that, use the private link you saved when you created the Exchange.";
  private static final String REISSUED = """
    Support sent you this link at your request. If you did not ask for it, you can ignore this email.

    """;
  private static final String ONLY_THIS_LINK = "We used this email address only to send you this link.";

  private final NoticeLinks links;

  // Throws IllegalStateException when the Exchange has no email, or lacks what the notice states.
  public Email compose(Exchange exchange, NoticeKind kind, @Nullable ActionToken token) {
    var to = exchange.email();
    if (to == null) {
      throw new IllegalStateException("Exchange %s has no email".formatted(exchange.publicId()));
    }
    return switch (kind) {
      case APPROVAL_NEEDED ->
        new Email(to, "Your Exchange needs your answer", approvalNeeded(exchange, token, "", ONLY_NOTICES));
      case REFUND_ADDRESS_NEEDED -> new Email(to, "Your Exchange needs a Refund Address",
        refundAddressNeeded(exchange, token, "", ONLY_NOTICES));
      case FINISHED -> new Email(to, "Your Exchange is finished", finished(exchange));
    };
  }

  // The email an operator sends a Guest with a new action link (#43), to the address the operator entered: the text of
  // the notice for what the Exchange waits for, opening with why it came and closing with what the address was used
  // for, since it is not the Exchange's email. Throws IllegalStateException when the Exchange waits for no answer.
  public Email composeReissue(Exchange exchange, String recipient, ActionToken token) {
    if (exchange.getCurrentState() == Exchange.Stage.AWAITING_APPROVAL && exchange.approval() != null) {
      return new Email(recipient, "A new link to answer for your Exchange",
        approvalNeeded(exchange, token, REISSUED, ONLY_THIS_LINK));
    }
    if (exchange.awaitsRefundAddress()) {
      return new Email(recipient, "A new link to give a Refund Address",
        refundAddressNeeded(exchange, token, REISSUED, ONLY_THIS_LINK));
    }
    throw new IllegalStateException("Exchange %s waits for no answer".formatted(exchange.publicId()));
  }

  private String approvalNeeded(Exchange exchange, @Nullable ActionToken token, String opening, String closing) {
    var approval = Objects.requireNonNull(exchange.approval(), "approval");
    return """
      Hello,

      %sThe rate for your Exchange %s has moved since you created it, so we need your answer before we go on.

      Amount received: %s
      New estimate: %s
      Answer before: %s

      Approve or decline the new estimate here:
      %s

      If you do not answer in time, your deposit is refunded.

      %s

      %s
      """.formatted(opening, exchange.publicId(), exchange.amountReceived(), approval.freshReceive(),
      DEADLINE.format(approval.deadline()), actionLink(exchange, token), KEEP_PRIVATE, closing);
  }

  private String refundAddressNeeded(Exchange exchange, @Nullable ActionToken token, String opening, String closing) {
    var reason = Objects.requireNonNull(exchange.refundReason(), "refundReason");
    return """
      Hello,

      %sYour Exchange %s cannot go ahead. %s

      We need an address to send it to. Give a Refund Address for %s here:
      %s

      Network fees are deducted from the refund.

      %s

      %s
      """.formatted(opening, exchange.publicId(), why(reason), exchange.pair().send(), actionLink(exchange, token),
      KEEP_PRIVATE, closing);
  }

  private String finished(Exchange exchange) {
    var payout = Objects.requireNonNull(exchange.payout(), "payout");
    return """
      Hello,

      Your Exchange %s is finished.

      You received: %s
      Transaction: %s

      See your Exchange here:
      %s

      %s
      """.formatted(exchange.publicId(), Objects.requireNonNull(payout.paidOut(), "paidOut"),
      Objects.requireNonNull(payout.transactionHash(), "transactionHash"), links.statusPage(exchange.publicId()),
      ONLY_NOTICES);
  }

  private String actionLink(Exchange exchange, @Nullable ActionToken token) {
    return links.actionLink(exchange.publicId(), Objects.requireNonNull(token, "token"));
  }

  private static String why(RefundReason reason) {
    return switch (reason) {
      case AMOUNT_OUTSIDE_LIMITS -> "The amount you sent is outside this pair's limits, so it cannot be exchanged "
        + "and will be refunded.";
      case ESTIMATE_DECLINED -> "You declined the new estimate, so your deposit will be refunded.";
      case APPROVAL_TIMED_OUT -> "The new estimate was not answered in time, so your deposit will be refunded.";
    };
  }
}

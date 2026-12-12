"use client";

import Link from "next/link";
import { useCallback, useEffect, useId, useRef, useState, type FormEvent, type ReactNode } from "react";

import {
  answerApproval,
  getExchange,
  giveRefundAddress,
  listAssets,
  type Approval,
  type ApprovalAnswer,
  type Asset,
  type Deposit,
  type Exchange,
  type LaterDeposit,
  type Payout,
  type Refund,
  type Result,
} from "@/api/guest-api";
import { assetLabel } from "@/exchange/asset-label";
import { newIdempotencyKey } from "@/exchange/creation-secrets";
import { isExchangeId } from "@/exchange/private-link";
import { EstimateNotice } from "@/site/guest-warnings";
import { SUPPORT_EMAIL } from "@/support/support-email";
import { supportMailto } from "@/support/support-mailto";

import { formatDeadline } from "./deadline";
import { explorerLink } from "./explorer-link";
import { isFinalStatus, statusLabel } from "./status-label";
import { useActionSecret } from "./use-action-secret";

// The status page of one Exchange, reached by its Exchange ID (ADR-0009). It reads the Exchange from the browser
// after the page loads, never while the server renders it, and reads it again after each answer until nothing can
// change. It is read-only unless it holds the Exchange's action secret, from the private link or from this browser.
// Only an action sends the secret, and only to exchange-service: the Refund Address an Exchange in Refund Pending
// waits for (#31), and the answer to a new Estimate an Exchange in Awaiting Approval waits for (#32).

type View =
  | { state: "loading" }
  | { state: "not found" }
  | { state: "unavailable" }
  | { state: "shown"; exchange: Exchange; stale: boolean };
// Each answer is kept with the Exchange ID it was asked for, so the page never shows one Exchange under another ID.
type Viewed = { exchangeId: string; view: View };

const LOADING: View = { state: "loading" };

const POLL_MS = 10_000;

export function ExchangeStatus({ exchangeId, pollMs = POLL_MS }: { exchangeId: string; pollMs?: number }) {
  const [viewed, setViewed] = useState<Viewed>({ exchangeId, view: LOADING });
  const [assets, setAssets] = useState<Asset[] | null>(null);
  const actionSecret = useActionSecret(exchangeId);
  // Anything other than a UUID names no Exchange, so it is never put in a request path.
  const wellFormed = isExchangeId(exchangeId);
  const view = viewed.exchangeId === exchangeId ? viewed.view : LOADING;
  // Every request about the Exchange, the poll's reads and an action's, is numbered when it is sent. An answer is
  // shown only when no answer to a later request was shown, so a read sent before an action and answered after it
  // never puts back what the action's answer replaced.
  const sent = useRef(0);
  const shown = useRef(0);
  const send = useCallback(() => ++sent.current, []);
  const isNews = useCallback((request: number) => {
    if (request < shown.current) {
      return false;
    }
    shown.current = request;
    return true;
  }, []);
  // An answer to an action is the Exchange as exchange-service then reads it, shown as a read would be.
  const showAnswer = useCallback(
    (request: number, answer: Result<Exchange>) => {
      if (answer.ok && isNews(request)) {
        setViewed({ exchangeId, view: { state: "shown", exchange: answer.value, stale: false } });
      }
    },
    [exchangeId, isNews],
  );
  const giveAddress = useCallback(
    async (refundAddress: string, secret: string, idempotencyKey: string) => {
      const request = send();
      const answer = await giveRefundAddress(exchangeId, refundAddress, secret, idempotencyKey);
      showAnswer(request, answer);
      return answer;
    },
    [exchangeId, send, showAnswer],
  );
  const answer = useCallback(
    async (given: ApprovalAnswer, secret: string, idempotencyKey: string) => {
      const request = send();
      const answered = await answerApproval(exchangeId, given, secret, idempotencyKey);
      showAnswer(request, answered);
      return answered;
    },
    [exchangeId, send, showAnswer],
  );
  const readAgain = useCallback(async () => {
    const request = send();
    showAnswer(request, await getExchange(exchangeId));
  }, [exchangeId, send, showAnswer]);

  useEffect(() => {
    if (!wellFormed) {
      return;
    }
    const controller = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    // The Assets are read with the Exchange until they name its coin to send, then no more. They are read on
    // their own, so a slow answer about them never holds back the Status, and only one such read is on its way.
    let known: Asset[] | null = null;
    let sendAsset: string | null = null;
    let readingAssets = false;

    const readAssets = async () => {
      if (readingAssets || (known?.some((asset) => asset.code === sendAsset) ?? false)) {
        return;
      }
      readingAssets = true;
      const listed = await listAssets(controller.signal);
      readingAssets = false;
      if (!controller.signal.aborted && listed.ok) {
        known = listed.value;
        setAssets(listed.value);
      }
    };

    const read = async () => {
      void readAssets();
      const request = send();
      const answer = await getExchange(exchangeId, controller.signal);
      if (controller.signal.aborted) {
        return;
      }
      if (answer.ok) {
        sendAsset = answer.value.send;
      }
      if (isNews(request) && !keepReading(answer)) {
        return;
      }
      timer = setTimeout(() => void read(), pollMs);
    };

    const keepReading = (answer: Result<Exchange>): boolean => {
      if (answer.ok) {
        setViewed({ exchangeId, view: { state: "shown", exchange: answer.value, stale: false } });
        return !isFinalStatus(answer.value.status);
      }
      if (answer.failure.kind === "not found") {
        setViewed({ exchangeId, view: { state: "not found" } });
        return false;
      }
      setViewed((last) => ({
        exchangeId,
        view:
          last.exchangeId === exchangeId && last.view.state === "shown"
            ? { ...last.view, stale: true }
            : { state: "unavailable" },
      }));
      return true;
    };

    void read();
    return () => {
      controller.abort();
      clearTimeout(timer);
    };
  }, [exchangeId, wellFormed, pollMs, send, isNews]);

  if (!wellFormed || view.state === "not found") {
    return (
      <div className="exchange-status">
        <p role="alert">
          No Exchange was found for this Exchange ID. Check it against the private link you saved or our email.
        </p>
      </div>
    );
  }
  if (view.state === "loading") {
    return <p className="exchange-status__note">Loading this Exchange…</p>;
  }
  if (view.state === "unavailable") {
    return (
      <p className="exchange-status__note" role="status">
        This Exchange cannot be shown right now. This page keeps trying.
      </p>
    );
  }

  const { exchange, stale } = view;
  // Under an open extra deposit the shown Status is Verifying; the panels follow the Stage's own Status.
  const panel = exchange.ownStatus ?? exchange.status;
  return (
    <div className="exchange-status">
      <dl className="exchange-status__details">
        <Detail term="Exchange ID">{exchange.exchangeId}</Detail>
        <Detail term="Status">{statusLabel(exchange.status)}</Detail>
        <Detail term="You send">{`${exchange.sendAmount.value} ${exchange.sendAmount.asset}`}</Detail>
        <Detail term="You get (Estimate)">{`${exchange.receiveAmount.value} ${exchange.receiveAmount.asset}`}</Detail>
      </dl>
      {stale && (
        <p className="exchange-status__note" role="status">
          The Status could not be refreshed just now. This page keeps trying.
        </p>
      )}
      {exchange.delayed && (
        <p className="exchange-status__note" role="status">
          This Exchange is taking longer than usual. Our team has been told and is looking into it.
          {FUNDS_SAFE_STATUSES.has(panel) && " Your funds are safe."}
        </p>
      )}
      {exchange.status === "VERIFYING" && (
        <VerifyingNotice exchangeId={exchange.exchangeId} reason={exchange.verifyingReason} />
      )}
      {panel === "AWAITING_APPROVAL" && exchange.approval && (
        <AwaitingApproval
          exchange={exchange}
          approval={exchange.approval}
          actionSecret={actionSecret}
          onAnswer={answer}
          onReadAgain={readAgain}
        />
      )}
      <EstimateNotice className="exchange-status__note" />
      {panel === "WAITING" && <DepositInstructions exchange={exchange} assets={assets} />}
      {panel === "EXPIRED" && <ExpiredNotice exchange={exchange} />}
      {panel === "REFUND_PENDING" && (
        <RefundPending
          exchange={exchange}
          actionSecret={actionSecret}
          asset={assets?.find((asset) => asset.code === exchange.send)}
          onGive={giveAddress}
          onReadAgain={readAgain}
        />
      )}
      {exchange.laterDeposits && (
        <LaterDeposits
          exchange={exchange}
          laterDeposits={exchange.laterDeposits}
          actionSecret={actionSecret}
          asset={assets?.find((asset) => asset.code === exchange.send)}
          onGive={giveAddress}
          onReadAgain={readAgain}
        />
      )}
      {(panel === "FAILED" || panel === "REFUNDED") && (
        <FailedDetails
          failed={panel === "FAILED"}
          reason={exchange.failedReason}
          refund={exchange.refund}
          network={assets?.find((asset) => asset.code === exchange.refund?.amount?.asset)?.network}
        />
      )}
      {exchange.payout && (
        <PayoutDetails
          payout={exchange.payout}
          network={assets?.find((asset) => asset.code === exchange.payout?.amount.asset)?.network}
        />
      )}
      {exchange.deposit && (
        <DepositProgress
          deposit={exchange.deposit}
          confirming={panel === "CONFIRMING"}
          network={assets?.find((asset) => asset.code === exchange.deposit?.amount.asset)?.network}
        />
      )}
      {actionSecret === null ? (
        <p className="exchange-status__note">
          This page only shows how the Exchange is going. To act on this Exchange, open the private link you saved when
          you created it, or the link in our email.
        </p>
      ) : (
        <p className="exchange-status__note">
          You can act on this Exchange here when it asks for your answer, such as approving a new Estimate or claiming a
          refund. Do not share its private link: anyone who has it can do the same.
        </p>
      )}
    </div>
  );
}

// Why an Exchange in Verifying is held, by the reason exchange-service answers, and how to reach support. It names no
// screening vendor, result or figure: the Guest is told what to do, not what was found.
const VERIFYING_REASONS: Record<string, string> = {
  DEPOSIT_SCREENING: "Your deposit is held for a compliance review before anything moves.",
};
const REVIEW = "Your Exchange is held for a review before anything moves.";

// An irregular deposit does not hold the Exchange, which goes on under its own Status. Its record may be returned or
// closed without a return, so the page promises neither.
const IRREGULAR_DEPOSIT = "IRREGULAR_DEPOSIT";
// A later deposit under review: the Guest is told only that it is under review, never why or what will happen to it,
// since a report on it may be due and must not be disclosed.
const DEPOSIT_REVIEW = "DEPOSIT_REVIEW";

// The notice of a deposit the Exchange did not take: its heading, what the page says of it and the support message.
const OTHER_DEPOSITS: Record<string, { heading: string; note: string; message: string }> = {
  [IRREGULAR_DEPOSIT]: {
    heading: "Another deposit to this address",
    note: "We received another deposit to this address that this Exchange did not take. Our team is handling it.",
    message: "I have a question about another deposit to my Exchange's address.",
  },
  [DEPOSIT_REVIEW]: {
    heading: "A later deposit to this address",
    note: "A later deposit to this address is under review. Our team is handling it.",
    message: "I have a question about a later deposit to my Exchange's address.",
  },
};

function VerifyingNotice({ exchangeId, reason }: { exchangeId: string; reason: string | undefined }) {
  const other = reason ? OTHER_DEPOSITS[reason] : undefined;
  const mailto = supportMailto(SUPPORT_EMAIL, {
    message: other ? other.message : "My Exchange is held for a review.",
    exchangeId,
  });
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-verifying">
      <h2 id="exchange-status-verifying">{other ? other.heading : "Held for review"}</h2>
      <p className="exchange-status__note">{other ? other.note : ((reason && VERIFYING_REASONS[reason]) ?? REVIEW)}</p>
      <p className="exchange-status__note">
        {other ? "For questions, write" : "Support may ask you for verification. Write"} to support at{" "}
        <a href={mailto}>{SUPPORT_EMAIL}</a>, quoting your Exchange ID {exchangeId}.
      </p>
    </section>
  );
}

function DepositInstructions({ exchange, assets }: { exchange: Exchange; assets: Asset[] | null }) {
  // A Deposit Address shown without its network invites a deposit on the wrong network, which may be lost.
  const asset = assets?.find((candidate) => candidate.code === exchange.send);
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-deposit">
      <h2 id="exchange-status-deposit">Send your deposit</h2>
      {asset ? (
        <>
          <dl className="exchange-status__details">
            <Detail term="Amount to send">{`${exchange.sendAmount.value} ${exchange.sendAmount.asset}`}</Detail>
            <Detail term="Network">{assetLabel(asset)}</Detail>
            <Detail term="Deposit Address">
              <code>{exchange.depositAddress}</code>
            </Detail>
            <Detail term="Send by">
              <time dateTime={exchange.depositDeadline}>{formatDeadline(exchange.depositDeadline)}</time>
            </Detail>
          </dl>
          <p className="exchange-status__note">
            Detection can take a few minutes after you send, so the Status may not change at once.
          </p>
        </>
      ) : (
        <p className="exchange-status__note" role="status">
          The deposit instructions cannot be shown right now. This page keeps trying.
        </p>
      )}
    </section>
  );
}

// No deposit arrived before the deadline. The link leaves this Exchange for the exchange form, with the same pair
// chosen; it is not an action on this Exchange, so it needs no action secret.
function ExpiredNotice({ exchange }: { exchange: Exchange }) {
  const query = new URLSearchParams({ send: exchange.send.toLowerCase(), receive: exchange.receive.toLowerCase() });
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-expired">
      <h2 id="exchange-status-expired">This Exchange has expired</h2>
      <p className="exchange-status__note">No deposit arrived before the deadline, so this Exchange has expired.</p>
      <p>
        <Link href={`/?${query.toString()}`}>Start a new Exchange</Link>
      </p>
    </section>
  );
}

// The deposit exchange-service has seen. The confirmations are shown only while they are what the Exchange waits
// for, as exchange-service counts them: the page states no count of its own.
function DepositProgress({
  deposit,
  confirming,
  network,
}: {
  deposit: Deposit;
  confirming: boolean;
  network: string | undefined;
}) {
  const link = network && explorerLink(network, deposit.transactionHash);
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-received">
      <h2 id="exchange-status-received">Your deposit</h2>
      <dl className="exchange-status__details">
        <Detail term="Amount received">{`${deposit.amount.value} ${deposit.amount.asset}`}</Detail>
        <Detail term="Transaction">
          {link ? (
            <a href={link} target="_blank" rel="noopener noreferrer">
              <code>{deposit.transactionHash}</code>
            </a>
          ) : (
            <code>{deposit.transactionHash}</code>
          )}
        </Detail>
        {confirming && (
          <Detail term="Confirmations">{`${deposit.confirmations} of ${deposit.requiredConfirmations}`}</Detail>
        )}
      </dl>
      {confirming && (
        <p className="exchange-status__note">The Exchange moves on once your deposit has the confirmations it needs.</p>
      )}
    </section>
  );
}

// The payout once the Venue confirmed it: what the Guest received, which may differ from the Estimate, and the
// transaction, linked once the network is known.
function PayoutDetails({ payout, network }: { payout: Payout; network: string | undefined }) {
  const link = network && explorerLink(network, payout.transactionHash);
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-payout">
      <h2 id="exchange-status-payout">Your payout</h2>
      <dl className="exchange-status__details">
        <Detail term="You received">{`${payout.amount.value} ${payout.amount.asset}`}</Detail>
        <Detail term="Payout transaction">
          {link ? (
            <a href={link} target="_blank" rel="noopener noreferrer">
              <code>{payout.transactionHash}</code>
            </a>
          ) : (
            <code>{payout.transactionHash}</code>
          )}
        </Detail>
      </dl>
    </section>
  );
}

// Why an Exchange is Failed or in Refund Pending, by the reason exchange-service answers. The two after Awaiting
// Approval (#32) state no threshold or timeout figure: both are configuration.
const FAILED_REASONS: Record<string, string> = {
  AMOUNT_OUTSIDE_LIMITS: "The amount received was outside this pair's minimum and maximum, so it cannot be exchanged.",
  ESTIMATE_DECLINED: "You declined the new Estimate, so this Exchange cannot be completed.",
  APPROVAL_TIMED_OUT: "No answer to the new Estimate came in time, so this Exchange cannot be completed.",
  REVIEW_REFUSED:
    "After a review, this deposit cannot be exchanged and is returned, so this Exchange cannot be completed.",
  EXCHANGE_FAILED: "The exchange could not be completed, so your deposit is returned.",
};

// Once the deposit has been swept, a delay holds funds the Guest cannot see moving (#40), so the notice says they are
// safe; before that the deposit is on its own network for the Guest to follow.
const FUNDS_SAFE_STATUSES: ReadonlySet<string> = new Set(["EXCHANGING", "SENDING"]);
const CANNOT_COMPLETE = "This Exchange cannot be completed.";

const FEES_NOTE = "Network fees are deducted from a refund, and no Margin is taken.";

// An Exchange in Refund Pending (#31): a refund is due and no Refund Address is on file. Why it cannot complete, that
// fees are deducted and no Margin is taken, and the form that gives the Refund Address, shown only with the action
// secret, which the server render never holds. Once the address is received, that the refund is being sent. A refund
// after the Guest declined a new Estimate or did not answer it (#32) is in Refund Pending while in flight: with a Refund
// Address given at creation there is nothing to claim, so it only says the refund is being sent. A Refund Address
// given while a return from the Venue waits for one is held for an operator to check (#40): no form, only that it is
// being checked.
function RefundPending({
  exchange,
  actionSecret,
  asset,
  onGive,
  onReadAgain,
}: {
  exchange: Exchange;
  actionSecret: string | null;
  asset: Asset | undefined;
  onGive: GiveRefundAddress;
  onReadAgain: () => Promise<void>;
}) {
  const state = exchange.refund?.state;
  const reason = exchange.failedReason;
  const unapproved = state === "REFUNDING" && (reason === "ESTIMATE_DECLINED" || reason === "APPROVAL_TIMED_OUT");
  const held = state === "ADDRESS_HELD";
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-refund-pending">
      <h2 id="exchange-status-refund-pending">{unapproved || held ? "Your refund" : "Claim your refund"}</h2>
      <p className="exchange-status__note">{(reason && FAILED_REASONS[reason]) ?? CANNOT_COMPLETE}</p>
      <p className="exchange-status__note">{FEES_NOTE}</p>
      {state === "REFUNDING" && (
        <p className="exchange-status__note">
          {unapproved
            ? "Your refund is being sent to your Refund Address."
            : "Your Refund Address was received, and your refund is being sent."}
        </p>
      )}
      {held && (
        <p className="exchange-status__note">
          Your Refund Address was received and is being checked before your refund is sent.
        </p>
      )}
      {state === "NO_REFUND_ADDRESS" &&
        (actionSecret === null ? (
          <p className="exchange-status__note">
            To give a Refund Address, open the private link you saved when you created this Exchange, or the link in our
            email.
          </p>
        ) : (
          <RefundAddressForm
            actionSecret={actionSecret}
            coin={asset ? assetLabel(asset) : exchange.send}
            onGive={onGive}
            onReadAgain={onReadAgain}
          />
        ))}
    </section>
  );
}

// What the Guest is told of each later deposit to the Deposit Address (#170): one line by its state, never why it is
// checked or what a check found. A refund waiting for an operator also says it is taking longer than usual (#208).
const LATER_DEPOSIT_STATES: Record<string, string> = {
  CHECKING: "Being checked before it can be refunded.",
  NO_REFUND_ADDRESS: "Waiting for your Refund Address.",
  ADDRESS_HELD: "Your Refund Address was received and is being checked before the refund is sent.",
  REFUNDING: "Being refunded to your Refund Address.",
  REFUNDED: "Refunded.",
  NOTHING_TO_REFUND: "Too small to refund after network fees.",
};

// Later deposits to the Deposit Address, under any Status (#170). While one waits for a Refund Address, the form asks
// for one; an Exchange that waits for its own Refund Address shows the form in its Refund Pending section instead.
function LaterDepositTransaction({ hash, network }: { hash: string; network: string | undefined }) {
  const link = network && explorerLink(network, hash);
  return link ? (
    <a href={link} target="_blank" rel="noopener noreferrer">
      <code>{hash}</code>
    </a>
  ) : (
    <code>{hash}</code>
  );
}

function LaterDeposits({
  exchange,
  laterDeposits,
  actionSecret,
  asset,
  onGive,
  onReadAgain,
}: {
  exchange: Exchange;
  laterDeposits: LaterDeposit[];
  actionSecret: string | null;
  asset: Asset | undefined;
  onGive: GiveRefundAddress;
  onReadAgain: () => Promise<void>;
}) {
  const wantsAddress =
    laterDeposits.some((deposit) => deposit.state === "NO_REFUND_ADDRESS") &&
    exchange.refund?.state !== "NO_REFUND_ADDRESS";
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-later-deposits">
      <h2 id="exchange-status-later-deposits">Later deposits to this address</h2>
      <ul>
        {laterDeposits.map((deposit) => (
          <li key={`${deposit.receivedAt}-${deposit.amount.value}`}>
            {`${deposit.amount.value} ${deposit.amount.asset}: ${LATER_DEPOSIT_STATES[deposit.state] ?? ""}`}
            {deposit.delayed &&
              " The refund is taking longer than usual. Our team has been told and is looking into it."}
            {deposit.state === "REFUNDED" &&
              deposit.refundedAmount &&
              ` ${deposit.refundedAmount.value} ${deposit.refundedAmount.asset} sent; network fees were deducted.`}
            {deposit.state === "REFUNDED" && deposit.transactionHash && (
              <>
                {" Transaction: "}
                <LaterDepositTransaction hash={deposit.transactionHash} network={asset?.network} />
              </>
            )}
          </li>
        ))}
      </ul>
      {wantsAddress &&
        (actionSecret === null ? (
          <p className="exchange-status__note">
            To give a Refund Address, open the private link you saved when you created this Exchange, or the link in our
            email.
          </p>
        ) : (
          <RefundAddressForm
            actionSecret={actionSecret}
            coin={asset ? assetLabel(asset) : exchange.send}
            onGive={onGive}
            onReadAgain={onReadAgain}
          />
        ))}
    </section>
  );
}

// An Exchange in Awaiting Approval (#32): the rate moved against the Guest between the Estimate and the deposit, so it
// waits for the Guest to approve the new Estimate or decline it. The original Estimate beside the new one, the
// deadline, and the buttons, shown only with the action secret, which the server render never holds. Once an answer is
// on file, which one. The copy states no threshold or timeout figure: both are configuration.
function AwaitingApproval({
  exchange,
  approval,
  actionSecret,
  onAnswer,
  onReadAgain,
}: {
  exchange: Exchange;
  approval: Approval;
  actionSecret: string | null;
  onAnswer: AnswerApproval;
  onReadAgain: () => Promise<void>;
}) {
  const amount = ({ value, asset }: { value: string; asset: string }) => `${value} ${asset}`;
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-approval">
      <h2 id="exchange-status-approval">A new Estimate needs your answer</h2>
      <p className="exchange-status__note">
        The rate moved against you since you saw the Estimate, so this Exchange waits for your answer.
      </p>
      <dl className="exchange-status__details">
        <Detail term="Original Estimate">{`${amount(exchange.sendAmount)} for ${amount(exchange.receiveAmount)}`}</Detail>
        <Detail term="New Estimate">{`${amount(approval.received)} for ${amount(approval.receive)}`}</Detail>
        <Detail term="Answer by">
          <time dateTime={approval.deadline}>{formatDeadline(approval.deadline)}</time>
        </Detail>
      </dl>
      {approval.answer === "APPROVED" && (
        <p className="exchange-status__note">You approved the new Estimate, and the Exchange continues.</p>
      )}
      {approval.answer === "DECLINED" && (
        <p className="exchange-status__note">You declined the new Estimate, so your deposit will be refunded.</p>
      )}
      {!approval.answer && (
        <>
          <p className="exchange-status__note">If no answer arrives by then, your deposit is refunded.</p>
          {actionSecret === null ? (
            <p className="exchange-status__note">
              To answer, open the private link you saved when you created this Exchange, or the link in our email.
            </p>
          ) : (
            <ApprovalButtons actionSecret={actionSecret} onAnswer={onAnswer} onReadAgain={onReadAgain} />
          )}
        </>
      )}
    </section>
  );
}

// Sends the Guest's answer to a new Estimate and shows the Exchange answered, unless a later answer was shown already.
type AnswerApproval = (
  answer: ApprovalAnswer,
  actionSecret: string,
  idempotencyKey: string,
) => Promise<Result<Exchange>>;

const APPROVAL_NOT_WANTED = "CSW-EXC-0032";
const ANSWER_TRY_AGAIN = "Your answer could not be sent just now. Try again.";

// Sends approve or decline with the action secret, as the Refund Address form sends an address. One Idempotency-Key is
// made for each answer and sent again with every retry of it, so a retry whose first answer was lost is answered as
// the first was; the other answer has its own. Both buttons wait while an answer is on its way. An Exchange that waits
// for no answer any more, as when the deadline passed or another tab answered first, is read again.
function ApprovalButtons({
  actionSecret,
  onAnswer,
  onReadAgain,
}: {
  actionSecret: string;
  onAnswer: AnswerApproval;
  onReadAgain: () => Promise<void>;
}) {
  const problemId = useId();
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const keys = useRef<Partial<Record<ApprovalAnswer, string>>>({});

  const give = async (answer: ApprovalAnswer) => {
    const idempotencyKey = (keys.current[answer] ??= newIdempotencyKey());
    setSending(true);
    setProblem(null);
    const answered = await onAnswer(answer, actionSecret, idempotencyKey);
    setSending(false);
    if (answered.ok) {
      return;
    }
    const { failure } = answered;
    if (failure.kind === "refused" && failure.code === ACTION_SECRET_REFUSED) {
      setProblem(CANNOT_ACT);
    } else if (
      failure.kind === "refused" &&
      (failure.code === APPROVAL_NOT_WANTED || failure.code === CONCURRENT_CHANGE)
    ) {
      await onReadAgain();
    } else {
      setProblem(ANSWER_TRY_AGAIN);
    }
  };

  return (
    <div className="exchange-status__refund-form">
      <p className="exchange-status__note">
        Approve to go on at the new Estimate, or decline to have your deposit refunded.
      </p>
      <button
        type="button"
        className="exchange-form__submit"
        disabled={sending}
        aria-describedby={problem ? problemId : undefined}
        onClick={() => void give("APPROVE")}
      >
        Approve
      </button>
      <button
        type="button"
        className="exchange-form__submit"
        disabled={sending}
        aria-describedby={problem ? problemId : undefined}
        onClick={() => void give("DECLINE")}
      >
        Decline
      </button>
      {problem && (
        <p className="exchange-form__message" id={problemId} role="alert">
          {problem}
        </p>
      )}
    </div>
  );
}

// Sends a Refund Address and shows the Exchange answered, unless a later answer was shown already.
type GiveRefundAddress = (
  refundAddress: string,
  actionSecret: string,
  idempotencyKey: string,
) => Promise<Result<Exchange>>;

const INVALID_REFUND_ADDRESS = "CSW-EXC-0016";
const REFUND_ADDRESS_REFUSED = "CSW-EXC-0048";
const CONCURRENT_CHANGE = "CSW-EXC-0022";
const ACTION_SECRET_REFUSED = "CSW-EXC-0030";
const REFUND_ADDRESS_NOT_WANTED = "CSW-EXC-0031";
const BLANK = "Enter your Refund Address.";
const CANNOT_ACT =
  "This link cannot act on this Exchange. Open the private link you saved when you created it, or the link in our " +
  "email.";
const TRY_AGAIN = "Your Refund Address could not be sent just now. Try again.";
const CHECK_ADDRESS = "Your Refund Address was not taken. Check it and send it again.";
// exchange-service takes no longer Refund Address.
const MAX_ADDRESS_LENGTH = 128;

// Sends the Refund Address the Guest typed, trimmed, with the action secret, and shows what exchange-service answers.
// One Idempotency-Key is made for each address and sent again with every retry of it, so a retry whose first answer
// was lost is answered as the first was. Every refusal keeps what was typed and says what to do. An Exchange that
// wants no address any more is read again. The field has no name, so a submit before the script runs sends nothing
// anywhere.
function RefundAddressForm({
  actionSecret,
  coin,
  onGive,
  onReadAgain,
}: {
  actionSecret: string;
  coin: string;
  onGive: GiveRefundAddress;
  onReadAgain: () => Promise<void>;
}) {
  const id = useId();
  const problemId = `${id}-problem`;
  const [address, setAddress] = useState("");
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const attempt = useRef<{ refundAddress: string; idempotencyKey: string } | null>(null);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const refundAddress = address.trim();
    if (!refundAddress) {
      setProblem(BLANK);
      return;
    }
    if (attempt.current?.refundAddress !== refundAddress) {
      attempt.current = { refundAddress, idempotencyKey: newIdempotencyKey() };
    }
    setSending(true);
    setProblem(null);
    const answer = await onGive(refundAddress, actionSecret, attempt.current.idempotencyKey);
    setSending(false);
    if (answer.ok) {
      return;
    }
    const { failure } = answer;
    if (failure.kind !== "refused") {
      setProblem(TRY_AGAIN);
    } else if (failure.code === ACTION_SECRET_REFUSED) {
      setProblem(CANNOT_ACT);
    } else if (failure.code === REFUND_ADDRESS_NOT_WANTED || failure.code === CONCURRENT_CHANGE) {
      await onReadAgain();
    } else {
      setProblem(
        failure.code === INVALID_REFUND_ADDRESS || failure.code === REFUND_ADDRESS_REFUSED
          ? failure.message
          : CHECK_ADDRESS,
      );
    }
  };

  return (
    <form className="exchange-status__refund-form" onSubmit={(event) => void submit(event)} noValidate>
      <label className="exchange-form__field" htmlFor={id}>
        <span className="exchange-form__label">{`Your Refund Address (${coin})`}</span>
      </label>
      <input
        id={id}
        type="text"
        autoComplete="off"
        spellCheck={false}
        autoCapitalize="none"
        maxLength={MAX_ADDRESS_LENGTH}
        value={address}
        onChange={(event) => setAddress(event.target.value)}
        aria-invalid={problem ? true : undefined}
        aria-describedby={problem ? problemId : undefined}
      />
      <button type="submit" className="exchange-form__submit" disabled={sending}>
        Send Refund Address
      </button>
      {problem && (
        <p className="exchange-form__message" id={problemId} role="alert">
          {problem}
        </p>
      )}
    </form>
  );
}

// A Failed or Refunded Exchange (#30): while Failed, why it cannot complete, from the reason exchange-service
// answers, and what happens to the deposit, from the refund's state. Once the refund is confirmed, the amount refunded
// and its transaction, linked once the network of the Asset sent is known. The page states no fee or limit figure of
// its own. An Exchange with no Refund Address is in Refund Pending instead (#31).
function FailedDetails({
  failed,
  reason,
  refund,
  network,
}: {
  failed: boolean;
  reason: string | undefined;
  refund: Refund | undefined;
  network: string | undefined;
}) {
  const state = refund?.state;
  const amount = refund?.amount && `${refund.amount.value} ${refund.amount.asset}`;
  const hash = refund?.transactionHash;
  const link = network && hash && explorerLink(network, hash);
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-refund">
      <h2 id="exchange-status-refund">{state === "REFUNDED" ? "Your refund" : "This Exchange cannot complete"}</h2>
      {failed && <p className="exchange-status__note">{(reason && FAILED_REASONS[reason]) ?? CANNOT_COMPLETE}</p>}
      {state === "REFUNDING" && (
        <p className="exchange-status__note">
          {amount
            ? `${amount} is being returned to your Refund Address.`
            : "Your deposit is being returned to your Refund Address."}{" "}
          {FEES_NOTE}
        </p>
      )}
      {state === "REFUNDED" && (
        <p className="exchange-status__note">
          Your deposit was returned to your Refund Address. Network fees were deducted, and no Margin was taken.
        </p>
      )}
      {state === "NOTHING_TO_REFUND" && (
        <p className="exchange-status__note">
          Your deposit is smaller than the network fee for returning it, so nothing can be refunded.
        </p>
      )}
      {state === "REFUNDED" && amount && hash && (
        <dl className="exchange-status__details">
          <Detail term="Refunded">{amount}</Detail>
          <Detail term="Refund transaction">
            {link ? (
              <a href={link} target="_blank" rel="noopener noreferrer">
                <code>{hash}</code>
              </a>
            ) : (
              <code>{hash}</code>
            )}
          </Detail>
        </dl>
      )}
    </section>
  );
}

function Detail({ term, children }: { term: string; children: ReactNode }) {
  return (
    <div>
      <dt>{term}</dt>
      <dd>{children}</dd>
    </div>
  );
}

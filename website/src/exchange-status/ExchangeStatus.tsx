"use client";

import Link from "next/link";
import { useEffect, useState, type ReactNode } from "react";

import {
  getExchange,
  listAssets,
  type Asset,
  type Deposit,
  type Exchange,
  type Payout,
  type Refund,
  type Result,
} from "@/api/guest-api";
import { assetLabel } from "@/exchange/asset-label";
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
// change. It is read-only unless it holds the Exchange's action secret, from the private link or from this browser,
// which no request carries yet: the actions that send it come with the Statuses that ask for them (#31, #32).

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

  useEffect(() => {
    if (!wellFormed) {
      return;
    }
    const controller = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    // The Assets are read with the Exchange until they name its coin to send, then no more. They are read on
    // their own, so a slow answer about them never holds back the Status, and only one such read is on its way.
    let known: Asset[] | null = null;
    let send: string | null = null;
    let readingAssets = false;

    const readAssets = async () => {
      if (readingAssets || (known?.some((asset) => asset.code === send) ?? false)) {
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
      const answer = await getExchange(exchangeId, controller.signal);
      if (controller.signal.aborted) {
        return;
      }
      if (answer.ok) {
        send = answer.value.send;
      }
      if (!keepReading(answer)) {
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
  }, [exchangeId, wellFormed, pollMs]);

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
        </p>
      )}
      {exchange.status === "VERIFYING" && (
        <VerifyingNotice exchangeId={exchange.exchangeId} reason={exchange.verifyingReason} />
      )}
      <EstimateNotice className="exchange-status__note" />
      {exchange.status === "WAITING" && <DepositInstructions exchange={exchange} assets={assets} />}
      {exchange.status === "EXPIRED" && <ExpiredNotice exchange={exchange} />}
      {(exchange.status === "FAILED" || exchange.status === "REFUNDED") && (
        <FailedDetails
          exchangeId={exchange.exchangeId}
          failed={exchange.status === "FAILED"}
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
          confirming={exchange.status === "CONFIRMING"}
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

function VerifyingNotice({ exchangeId, reason }: { exchangeId: string; reason: string | undefined }) {
  const mailto = supportMailto(SUPPORT_EMAIL, { message: "My Exchange is held for a review.", exchangeId });
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-verifying">
      <h2 id="exchange-status-verifying">Held for review</h2>
      <p className="exchange-status__note">{(reason && VERIFYING_REASONS[reason]) ?? REVIEW}</p>
      <p className="exchange-status__note">
        Support may ask you for verification. Write to support at <a href={mailto}>{SUPPORT_EMAIL}</a>, quoting your
        Exchange ID {exchangeId}.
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

// Why an Exchange is Failed, by the reason exchange-service answers.
const FAILED_REASONS: Record<string, string> = {
  AMOUNT_OUTSIDE_LIMITS: "The amount received was outside this pair's minimum and maximum, so it cannot be exchanged.",
};
const CANNOT_COMPLETE = "This Exchange cannot be completed.";

// A Failed or Refunded Exchange (#30): while Failed, why it cannot complete, from the reason exchange-service
// answers, and what happens to the deposit, from the refund's state. Once the refund is confirmed, the amount refunded and its
// transaction, linked once the network of the Asset sent is known. The page states no fee or limit figure of its own.
function FailedDetails({
  exchangeId,
  failed,
  reason,
  refund,
  network,
}: {
  exchangeId: string;
  failed: boolean;
  reason: string | undefined;
  refund: Refund | undefined;
  network: string | undefined;
}) {
  const state = refund?.state;
  const amount = refund?.amount && `${refund.amount.value} ${refund.amount.asset}`;
  const hash = refund?.transactionHash;
  const link = network && hash && explorerLink(network, hash);
  const mailto = supportMailto(SUPPORT_EMAIL, { message: "My Exchange could not be refunded.", exchangeId });
  return (
    <section className="exchange-status__deposit" aria-labelledby="exchange-status-refund">
      <h2 id="exchange-status-refund">{state === "REFUNDED" ? "Your refund" : "This Exchange cannot complete"}</h2>
      {failed && <p className="exchange-status__note">{(reason && FAILED_REASONS[reason]) ?? CANNOT_COMPLETE}</p>}
      {state === "REFUNDING" && (
        <p className="exchange-status__note">
          {amount
            ? `${amount} is being returned to your Refund Address.`
            : "Your deposit is being returned to your Refund Address."}{" "}
          Network fees are deducted from a refund, and no Margin is taken.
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
      {state === "NO_REFUND_ADDRESS" && (
        <p className="exchange-status__note">
          No Refund Address is on file, so your deposit cannot be returned yet. Write to support at{" "}
          <a href={mailto}>{SUPPORT_EMAIL}</a>, quoting your Exchange ID {exchangeId}.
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

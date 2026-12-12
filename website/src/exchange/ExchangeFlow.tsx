"use client";

import Link from "next/link";
import { useRef, useState } from "react";

import {
  createExchange,
  type CreationAttempt,
  type CreationRequest,
  type Exchange,
  type Failure,
} from "@/api/guest-api";
import { EstimateNotice } from "@/site/guest-warnings";

import { assetLabel } from "./asset-label";
import { CopyButton } from "./CopyButton";
import { newAttempt } from "./creation-secrets";
import { DepositInstructions } from "./DepositInstructions";
import { keepExchange } from "./exchange-store";
import { ExchangeForm, type CreationErrors, type Draft, type RequestedPair } from "./ExchangeForm";
import { privateLinkPath } from "./private-link";
import type { Scan } from "./QrScanner";

// The Guest's path from the exchange form to a created Exchange: the form, a review, and then the Exchange ID, the
// private link to save and the deposit instructions. The action secret and the idempotency key are made here, in
// the browser, when the Guest confirms (ADR-0012), and sent again unchanged when the same creation is retried.

export const NOT_CONFIRMED =
  "We could not confirm that your Exchange was created. Try again: retrying never creates a second Exchange.";
export const UNAVAILABLE = "The Exchange could not be created right now. Try again in a moment.";
export const SCREENING_REFUSED =
  "This Recipient Address cannot receive an Exchange. Use another address of your own, or contact support.";
export const REFUND_SCREENING_REFUSED =
  "This Refund Address cannot be used for an Exchange. Use another address of your own, or contact support.";
export const NOT_ACCEPTED = "This was not accepted. Check it and try again.";
export const COULD_NOT_CREATE =
  "The Exchange could not be created. Check your entries and try again, or contact support.";
export const CREATION_PAUSED = "New Exchanges of this pair are paused for now. Try again later.";
export const TOO_MANY_ATTEMPTS = "Too many Exchanges were started from your connection recently. Try again later.";
export const TOO_MANY_WAITING =
  "Too many Exchanges started from your connection are waiting for a deposit. Send the deposit for one of them, or wait for them to expire, before starting another.";
export const NO_DEPOSIT_ADDRESS = "New Exchanges sending this coin cannot be taken right now. Try again later.";
export const SAVE_THE_LINK =
  "Save this private link now, for example as a bookmark or in a password manager. It is what lets you approve a new Estimate or claim a refund, and anyone who has it can do the same, so do not share it. The Exchange ID alone only shows the status.";
export const NOT_KEPT =
  "This browser could not keep a copy of the link, so save it now: it cannot be shown to you again.";

// The policies open in a new tab, so that reading one does not leave the review and lose the Guest's entries.
const NEW_TAB = { target: "_blank", rel: "noopener noreferrer" } as const;
const AMOUNT_REFUSALS = new Set(["CSW-EXC-0008", "CSW-EXC-0009", "CSW-EXC-0010", "CSW-EXC-0011"]);
// Refusals of the creation as a whole that say why and what the Guest can do, never a configured figure (#46).
const FORM_REFUSALS: Readonly<Record<string, string>> = {
  "CSW-EXC-0021": CREATION_PAUSED,
  "CSW-EXC-0027": TOO_MANY_ATTEMPTS,
  "CSW-EXC-0028": TOO_MANY_WAITING,
  "CSW-EXC-0029": NO_DEPOSIT_ADDRESS,
};
const DETAIL_FIELDS = ["recipientAddress", "refundAddress", "email"] as const;

type Step =
  | { kind: "form" }
  | { kind: "review"; draft: Draft }
  | { kind: "created"; exchange: Exchange; link: string; kept: boolean; draft: Draft };
type Attempt = CreationAttempt & { request: string };

export function ExchangeFlow({
  requested,
  debounceMs,
  scan,
  now,
}: {
  requested?: RequestedPair;
  debounceMs?: number;
  scan?: Scan;
  now?: () => number;
}) {
  const [step, setStep] = useState<Step>({ kind: "form" });
  const [errors, setErrors] = useState<CreationErrors>({});
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  // Refs rather than state, so that a second press before React re-renders still sees the first.
  const inFlight = useRef(false);
  const attempt = useRef<Attempt | null>(null);

  const onReview = (draft: Draft) => {
    setProblem(null);
    setStep({ kind: "review", draft });
  };

  const create = async (draft: Draft) => {
    if (inFlight.current) {
      return;
    }
    inFlight.current = true;
    setSending(true);
    setProblem(null);
    let result;
    let current: Attempt;
    try {
      const request = toRequest(draft);
      const key = JSON.stringify(request);
      // The same request is retried with the same key and secret, so exchange-service creates one Exchange.
      current = attempt.current?.request === key ? attempt.current : { request: key, ...newAttempt() };
      attempt.current = current;
      result = await createExchange(request, current);
    } catch {
      // Nothing was sent, for example because the browser could not make the secrets: the Guest can try again.
      setProblem(UNAVAILABLE);
      return;
    } finally {
      inFlight.current = false;
      setSending(false);
    }
    if (result.ok) {
      const exchange = result.value;
      attempt.current = null;
      const kept = keepExchange(exchange, current.actionSecret);
      const link = `${window.location.origin}${privateLinkPath(exchange.exchangeId, current.actionSecret)}`;
      setStep({ kind: "created", exchange, link, kept, draft });
      return;
    }
    if (result.failure.kind === "refused") {
      // A refused request is never sent again as it was: the corrected one gets a new key and secret.
      attempt.current = null;
      setErrors(errorsFor(result.failure));
      setStep({ kind: "form" });
      return;
    }
    setProblem(result.failure.kind === "unavailable" ? UNAVAILABLE : NOT_CONFIRMED);
  };

  return (
    <>
      <ExchangeForm
        requested={requested}
        debounceMs={debounceMs}
        onReview={onReview}
        errors={errors}
        hidden={step.kind !== "form"}
        scan={scan}
      />
      {step.kind === "review" && (
        <Review
          draft={step.draft}
          sending={sending}
          problem={problem}
          onBack={() => setStep({ kind: "form" })}
          onCreate={() => void create(step.draft)}
        />
      )}
      {step.kind === "created" && (
        <Created exchange={step.exchange} link={step.link} kept={step.kept} draft={step.draft} now={now} />
      )}
    </>
  );
}

function Review({
  draft,
  sending,
  problem,
  onBack,
  onCreate,
}: {
  draft: Draft;
  sending: boolean;
  problem: string | null;
  onBack: () => void;
  onCreate: () => void;
}) {
  const label = (code: string) => {
    const asset = draft.assets.find((candidate) => candidate.code === code);
    return asset ? assetLabel(asset) : code;
  };
  const { sendAmount, receiveAmount } = draft.estimate;
  return (
    <section className="review" aria-labelledby="review-heading">
      <h2 id="review-heading">Review your Exchange</h2>
      <dl className="review__details">
        <div>
          <dt>You send</dt>
          <dd>{`${sendAmount.value} ${sendAmount.asset} (${label(draft.pair.send)})`}</dd>
        </div>
        <div>
          <dt>You get about</dt>
          <dd>{`${receiveAmount.value} ${receiveAmount.asset} (${label(draft.pair.receive)})`}</dd>
        </div>
        <div>
          <dt>Recipient Address</dt>
          <dd>
            <code>{draft.recipientAddress}</code>
          </dd>
        </div>
        <div>
          <dt>Refund Address</dt>
          <dd>
            {draft.refundAddress ? (
              <code>{draft.refundAddress}</code>
            ) : (
              "None given. If the Exchange cannot complete, we will ask you for one."
            )}
          </dd>
        </div>
        <div>
          <dt>Email</dt>
          <dd>{draft.email || "None given."}</dd>
        </div>
      </dl>
      <EstimateNotice className="exchange-form__notice" />
      <p>
        By creating the Exchange you agree to our{" "}
        <Link href="/terms" {...NEW_TAB}>
          Terms of Service
        </Link>
        ,{" "}
        <Link href="/privacy" {...NEW_TAB}>
          Privacy Policy
        </Link>{" "}
        and{" "}
        <Link href="/aml-kyc" {...NEW_TAB}>
          AML/KYC policy
        </Link>
        .
      </p>
      {problem && (
        <p className="exchange-form__message" role="alert">
          {problem}
        </p>
      )}
      <div className="review__actions">
        <button type="button" onClick={onBack} disabled={sending}>
          Back
        </button>
        <button type="button" onClick={onCreate} disabled={sending}>
          {sending ? "Creating…" : problem ? "Try again" : "Create Exchange"}
        </button>
      </div>
    </section>
  );
}

function Created({
  exchange,
  link,
  kept,
  draft,
  now,
}: {
  exchange: Exchange;
  link: string;
  kept: boolean;
  draft: Draft;
  now?: () => number;
}) {
  return (
    <section className="created" aria-labelledby="created-heading">
      <h2 id="created-heading">Your Exchange is created</h2>
      <dl className="review__details">
        <div>
          <dt>Exchange ID</dt>
          <dd>
            <code>{exchange.exchangeId}</code>
          </dd>
        </div>
        <div>
          <dt>Your private link</dt>
          <dd>
            <code className="created__link">{link}</code>
            <CopyButton text={link} label="Copy link" />
          </dd>
        </div>
      </dl>
      <p className="created__save" role="note">
        {SAVE_THE_LINK}
      </p>
      {!kept && (
        <p className="exchange-form__message" role="alert">
          {NOT_KEPT}
        </p>
      )}
      <DepositInstructions exchange={exchange} assets={draft.assets} now={now} />
    </section>
  );
}

function toRequest(draft: Draft): CreationRequest {
  return {
    pair: draft.pair,
    side: draft.side,
    amount: draft.amount,
    recipientAddress: draft.recipientAddress,
    refundAddress: draft.refundAddress,
    email: draft.email,
  };
}

function errorsFor(failure: Extract<Failure, { kind: "refused" }>): CreationErrors {
  switch (failure.code) {
    case "CSW-EXC-0015":
      return { fields: { recipientAddress: { message: failure.message, causes: true } } };
    case "CSW-EXC-0016":
      return { fields: { refundAddress: { message: failure.message, causes: true } } };
    case "CSW-EXC-0017":
      return { fields: { recipientAddress: { message: SCREENING_REFUSED } } };
    case "CSW-EXC-0048":
      return { fields: { refundAddress: { message: REFUND_SCREENING_REFUSED } } };
  }
  const formRefusal = FORM_REFUSALS[failure.code];
  if (formRefusal !== undefined) {
    return { form: formRefusal };
  }
  if (AMOUNT_REFUSALS.has(failure.code)) {
    return { fields: { amount: { message: failure.message } } };
  }
  const named = DETAIL_FIELDS.filter((field) => failure.fields?.includes(field));
  if (named.length > 0 && named.length === failure.fields?.length) {
    return { fields: Object.fromEntries(named.map((field) => [field, { message: NOT_ACCEPTED }])) };
  }
  return { form: COULD_NOT_CREATE };
}

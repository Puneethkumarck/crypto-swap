"use client";

import {
  useCallback,
  useEffect,
  useId,
  useMemo,
  useState,
  type ChangeEvent,
  type FormEvent,
  type ReactNode,
} from "react";

import {
  getEstimate,
  getLimits,
  listAssets,
  listPairs,
  type Asset,
  type AssetCode,
  type Estimate,
  type Failure,
  type Limits,
  type Pair,
  type Result,
  type Side,
} from "@/api/guest-api";

import { checkAmount } from "./amount";
import { assetLabel } from "./asset-label";
import { checkDetails, trimAddress, type DetailErrors, type DetailField, type Details } from "./details";
import { QrScanner, type Scan } from "./QrScanner";

// The Guest's exchange form: the pair, an amount on either side and the live Estimate with the pair's limits, then
// the Recipient Address, an optional Refund Address and an optional email. Review hands the whole draft up.
// Every call to exchange-service is made from the browser after the page loads, never while it is built.

export type RequestedPair = { send?: string; receive?: string };

// Everything the Guest reviews before creating the Exchange.
export type Draft = Details & { pair: Pair; side: Side; amount: string; estimate: Estimate; assets: Asset[] };

// A refusal of the creation, shown where it belongs. `causes` adds the common reasons an address is refused.
export type FieldError = { message: string; causes?: boolean };
export type CreationErrors = {
  fields?: Partial<Record<DetailField | "amount", FieldError>>;
  form?: string;
};

export const ESTIMATE_NEEDED = "Enter an amount and wait for its Estimate before you review the Exchange.";
export const EMAIL_NOTICE = "Optional. We use it only for notices about this Exchange.";
const NO_ERRORS: CreationErrors = {};
const EMPTY_DETAILS: Details = { recipientAddress: "", refundAddress: "", email: "" };

type Catalog = { state: "loading" } | { state: "unavailable" } | { state: "ready"; assets: Asset[]; pairs: Pair[] };
type Entered = { side: Side; text: string };
type EstimateQuery = { key: string; pair: Pair; side: Side; amount: string };
type Answered<T> = { key: string; result: Result<T> };

const DEFAULT_PAIR: Pair = { send: "BTC", receive: "ETH" };
// Refusals whose message exchange-service writes for the Guest (guest-estimate spec): it names the limit or rule.
const AMOUNT_REFUSALS = new Set(["CSW-EXC-0008", "CSW-EXC-0009", "CSW-EXC-0010", "CSW-EXC-0011"]);

export function ExchangeForm({
  requested = {},
  debounceMs = 300,
  onReview = () => {},
  errors = NO_ERRORS,
  hidden = false,
  scan,
}: {
  requested?: RequestedPair;
  debounceMs?: number;
  onReview?: (draft: Draft) => void;
  errors?: CreationErrors;
  hidden?: boolean;
  scan?: Scan;
}) {
  const ids = useId();
  const [catalog, setCatalog] = useState<Catalog>({ state: "loading" });
  const [pair, setPair] = useState<Pair | null>(null);
  const [entered, setEntered] = useState<Entered>({ side: "SEND", text: "" });
  const [limits, setLimits] = useState<Answered<Limits> | null>(null);
  const [estimate, setEstimate] = useState<Answered<Estimate> | null>(null);
  const [details, setDetails] = useState<Details>(EMPTY_DETAILS);
  const [checked, setChecked] = useState<DetailErrors>({});
  const [needsEstimate, setNeedsEstimate] = useState(false);
  // A refusal of the creation stays shown until the Guest changes what it is about.
  const [refusal, setRefusal] = useState<CreationErrors>(errors);
  const [refusalSeen, setRefusalSeen] = useState<CreationErrors>(errors);
  if (errors !== refusalSeen) {
    setRefusalSeen(errors);
    setRefusal(errors);
  }

  const setDetail = useCallback((field: DetailField, value: string) => {
    setDetails((current) => ({ ...current, [field]: value }));
    setChecked((current) => ({ ...current, [field]: undefined }));
    setRefusal((current) => ({ ...current, fields: { ...current.fields, [field]: undefined } }));
  }, []);
  const onScanned = useCallback((address: string) => setDetail("recipientAddress", address), [setDetail]);

  useEffect(() => {
    const controller = new AbortController();
    void Promise.all([listAssets(controller.signal), listPairs(controller.signal)]).then(([assets, pairs]) => {
      if (controller.signal.aborted) {
        return;
      }
      // A pair naming an Asset the form cannot label or check amounts for is not offered.
      const known = new Set(assets.ok ? assets.value.map((asset) => asset.code) : []);
      const usable = pairs.ok
        ? pairs.value.filter((listed) => known.has(listed.send) && known.has(listed.receive))
        : [];
      if (!assets.ok || usable.length === 0) {
        setCatalog({ state: "unavailable" });
        return;
      }
      setCatalog({ state: "ready", assets: assets.value, pairs: usable });
      setPair(chosenPair(requested, usable));
    });
    return () => controller.abort();
    // The link is read once, when the form opens.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const pairKey = pair ? `${pair.send}-${pair.receive}` : null;

  useEffect(() => {
    if (!pair || !pairKey) {
      return;
    }
    const controller = new AbortController();
    void getLimits(pair, controller.signal).then((result) => {
      if (!controller.signal.aborted) {
        setLimits({ key: pairKey, result });
      }
    });
    return () => controller.abort();
  }, [pair, pairKey]);

  const assets = catalog.state === "ready" ? catalog.assets : [];
  const assetOf = (code: AssetCode) => assets.find((asset) => asset.code === code);
  const enteredAsset = pair ? assetOf(entered.side === "SEND" ? pair.send : pair.receive) : undefined;
  const check = enteredAsset && entered.text !== "" ? checkAmount(entered.text, enteredAsset) : null;

  const query = useMemo<EstimateQuery | null>(
    () =>
      pair && check?.ok
        ? { key: `${pairKey}|${entered.side}|${entered.text}`, pair, side: entered.side, amount: entered.text }
        : null,
    [pair, pairKey, check?.ok, entered],
  );

  useEffect(() => {
    if (!query) {
      return;
    }
    const controller = new AbortController();
    const timer = setTimeout(() => {
      void getEstimate(query, controller.signal).then((result) => {
        if (!controller.signal.aborted) {
          setEstimate({ key: query.key, result });
        }
      });
    }, debounceMs);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [query, debounceMs]);

  if (catalog.state === "loading") {
    return <p className="exchange-form__status">Loading the coins you can exchange…</p>;
  }
  if (catalog.state === "unavailable" || !pair) {
    return (
      <p className="exchange-form__status" role="alert">
        The exchange is not available right now. Try again later.
      </p>
    );
  }

  const answer = query && estimate?.key === query.key ? estimate.result : null;
  const shown = answer?.ok ? answer.value : null;
  const amountRefusal = refusal.fields?.amount?.message ?? null;
  const message =
    check && !check.ok
      ? check.message
      : answer && !answer.ok
        ? failureMessage(answer.failure)
        : (amountRefusal ?? null);
  const pairLimits = shown ?? (limits?.key === pairKey && limits.result.ok ? limits.result.value : null);
  const limitsUnavailable = !shown && limits?.key === pairKey && !limits.result.ok;

  const sendCodes = unique(catalog.pairs.map((listed) => listed.send));
  const receiveCodes = catalog.pairs.filter((listed) => listed.send === pair.send).map((listed) => listed.receive);

  const fieldValue = (side: Side) => {
    if (entered.side === side) {
      return entered.text;
    }
    if (!shown) {
      return "";
    }
    return side === "SEND" ? shown.sendAmount.value : shown.receiveAmount.value;
  };

  const forgetAmountRefusal = () => {
    setNeedsEstimate(false);
    setRefusal((current) => ({ ...current, form: undefined, fields: { ...current.fields, amount: undefined } }));
  };

  const onAmount = (side: Side) => (event: ChangeEvent<HTMLInputElement>) => {
    forgetAmountRefusal();
    setEntered({ side, text: event.target.value });
  };

  const onSendAsset = (event: ChangeEvent<HTMLSelectElement>) => {
    forgetAmountRefusal();
    setPair(withSend(catalog.pairs, pair, event.target.value as AssetCode));
  };

  const onReceiveAsset = (event: ChangeEvent<HTMLSelectElement>) => {
    forgetAmountRefusal();
    setPair({ send: pair.send, receive: event.target.value as AssetCode });
  };

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmed = { ...details, email: details.email.trim() };
    const found = checkDetails(trimmed);
    setChecked(found);
    setRefusal((current) => ({ ...current, form: undefined }));
    setNeedsEstimate(!shown);
    if (shown && Object.keys(found).length === 0) {
      onReview({ ...trimmed, pair, side: entered.side, amount: entered.text, estimate: shown, assets });
    }
  };

  const fieldError = (field: DetailField): FieldError | null => {
    const local = checked[field];
    return local ? { message: local } : (refusal.fields?.[field] ?? null);
  };
  const formMessage = needsEstimate ? ESTIMATE_NEEDED : (refusal.form ?? null);
  const formMessageId = `${ids}-form-message`;

  const messageId = `${ids}-message`;
  const sides: { side: Side; title: string; code: AssetCode; codes: AssetCode[]; onAsset: typeof onSendAsset }[] = [
    { side: "SEND", title: "You send", code: pair.send, codes: sendCodes, onAsset: onSendAsset },
    { side: "RECEIVE", title: "You get", code: pair.receive, codes: receiveCodes, onAsset: onReceiveAsset },
  ];

  return (
    <form className="exchange-form" aria-label="Exchange" onSubmit={onSubmit} noValidate hidden={hidden}>
      {sides.map(({ side, title, code, codes, onAsset }) => {
        const invalid = entered.side === side && message !== null;
        return (
          <fieldset className="exchange-form__side" key={side}>
            <legend>{title}</legend>
            <div className="exchange-form__row">
              <label className="exchange-form__field">
                <span className="exchange-form__label">{side === "SEND" ? "Amount to send" : "Amount to get"}</span>
                <input
                  type="text"
                  inputMode="decimal"
                  autoComplete="off"
                  spellCheck={false}
                  placeholder="0.0"
                  value={fieldValue(side)}
                  onChange={onAmount(side)}
                  aria-invalid={invalid || undefined}
                  aria-describedby={invalid ? messageId : undefined}
                />
              </label>
              <label className="exchange-form__field">
                <span className="exchange-form__label">{side === "SEND" ? "Coin to send" : "Coin to get"}</span>
                <select value={code} onChange={onAsset}>
                  {codes.map((option) => {
                    const asset = assetOf(option);
                    return (
                      <option key={option} value={option}>
                        {asset ? assetLabel(asset) : option}
                      </option>
                    );
                  })}
                </select>
              </label>
            </div>
            {invalid && (
              <p className="exchange-form__message" id={messageId} role="alert">
                {message}
              </p>
            )}
          </fieldset>
        );
      })}
      {pairLimits && (
        <dl className="exchange-form__limits">
          <div>
            <dt>Minimum</dt>
            <dd>{`${pairLimits.minimum.value} ${pairLimits.minimum.asset}`}</dd>
          </div>
          <div>
            <dt>Maximum</dt>
            <dd>{`${pairLimits.maximum.value} ${pairLimits.maximum.asset}`}</dd>
          </div>
        </dl>
      )}
      {limitsUnavailable && (
        <p className="exchange-form__status">This pair is not available right now. Try again later.</p>
      )}
      <p className="exchange-form__notice">
        The Estimate is not a guarantee. Rates float, so the amount you receive is set when your deposit is exchanged
        and can be higher or lower than shown.
      </p>
      <fieldset className="exchange-form__side">
        <legend>Your details</legend>
        <DetailInput
          id={`${ids}-recipient`}
          label="Recipient Address"
          hint={`Your own ${assetOf(pair.receive) ? assetLabel(assetOf(pair.receive) as Asset) : pair.receive} address, which receives the coins you get.`}
          value={details.recipientAddress}
          onChange={(value) => setDetail("recipientAddress", trimAddress(value))}
          error={fieldError("recipientAddress")}
        >
          {/* Not rendered while the form is hidden, so a camera left on stops when the review is shown. */}
          {!hidden && <QrScanner onScanned={onScanned} scan={scan} />}
        </DetailInput>
        <DetailInput
          id={`${ids}-refund`}
          label="Refund Address (optional)"
          hint={`Your own ${assetOf(pair.send) ? assetLabel(assetOf(pair.send) as Asset) : pair.send} address, where we return your deposit if the Exchange cannot complete.`}
          value={details.refundAddress}
          onChange={(value) => setDetail("refundAddress", trimAddress(value))}
          error={fieldError("refundAddress")}
        />
        <DetailInput
          id={`${ids}-email`}
          label="Email (optional)"
          hint={EMAIL_NOTICE}
          type="email"
          value={details.email}
          onChange={(value) => setDetail("email", value)}
          error={fieldError("email")}
        />
      </fieldset>
      <button
        type="submit"
        className="exchange-form__submit"
        aria-describedby={formMessage ? formMessageId : undefined}
      >
        Review
      </button>
      {formMessage && (
        <p className="exchange-form__message" id={formMessageId} role="alert">
          {formMessage}
        </p>
      )}
    </form>
  );
}

export const ADDRESS_CAUSES = [
  "It is an address for another coin or network, such as an Ethereum address for BTC.",
  "A character was missing, changed or added when it was copied or typed.",
  "It was cut short when it was copied.",
];

function DetailInput({
  id,
  label,
  hint,
  value,
  onChange,
  error,
  type = "text",
  children,
}: {
  id: string;
  label: string;
  hint: string;
  value: string;
  onChange: (value: string) => void;
  error: FieldError | null;
  type?: "text" | "email";
  children?: ReactNode;
}) {
  const hintId = `${id}-hint`;
  const errorId = `${id}-error`;
  return (
    <div className="exchange-form__detail">
      <label className="exchange-form__field" htmlFor={id}>
        <span className="exchange-form__label">{label}</span>
      </label>
      <input
        id={id}
        type={type}
        autoComplete={type === "email" ? "email" : "off"}
        spellCheck={false}
        autoCapitalize="none"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${hintId} ${errorId}` : hintId}
      />
      <p className="exchange-form__hint" id={hintId}>
        {hint}
      </p>
      {children}
      {error && (
        <div className="exchange-form__message" id={errorId} role="alert">
          <p>{error.message}</p>
          {error.causes && (
            <>
              <p>Common causes:</p>
              <ul>
                {ADDRESS_CAUSES.map((cause) => (
                  <li key={cause}>{cause}</li>
                ))}
              </ul>
            </>
          )}
        </div>
      )}
    </div>
  );
}

function chosenPair(requested: RequestedPair, pairs: Pair[]): Pair {
  const listed = (send?: string, receive?: string) =>
    pairs.find((candidate) => candidate.send === send && candidate.receive === receive);
  return (
    listed(requested.send, requested.receive) ?? listed(DEFAULT_PAIR.send, DEFAULT_PAIR.receive) ?? (pairs[0] as Pair)
  );
}

// Picking the coin already on the receive side swaps the two, so the Guest never meets an unlisted pair.
function withSend(pairs: Pair[], current: Pair, send: AssetCode): Pair {
  const listed = (receive: AssetCode) =>
    pairs.some((candidate) => candidate.send === send && candidate.receive === receive);
  if (send === current.receive && listed(current.send)) {
    return { send, receive: current.send };
  }
  if (listed(current.receive)) {
    return { send, receive: current.receive };
  }
  const first = pairs.find((candidate) => candidate.send === send);
  return first ?? current;
}

function failureMessage(failure: Failure): string | null {
  switch (failure.kind) {
    case "aborted":
      return null;
    case "unavailable":
      return "The Estimate is not available right now. Try again later.";
    case "refused":
      if (AMOUNT_REFUSALS.has(failure.code)) {
        return failure.message;
      }
      return "The Estimate could not be worked out. Try again later.";
    case "failed":
      return "The Estimate could not be worked out. Try again later.";
  }
}

function unique<T>(items: T[]): T[] {
  return [...new Set(items)];
}

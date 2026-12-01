"use client";

import { useEffect, useId, useMemo, useState, type ChangeEvent } from "react";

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

// The Guest's exchange form: the pair, an amount on either side and the live Estimate with the pair's limits.
// Every call to exchange-service is made from the browser after the page loads, never while it is built.

export type RequestedPair = { send?: string; receive?: string };

type Catalog = { state: "loading" } | { state: "unavailable" } | { state: "ready"; assets: Asset[]; pairs: Pair[] };
type Entered = { side: Side; text: string };
type EstimateQuery = { key: string; pair: Pair; side: Side; amount: string };
type Answered<T> = { key: string; result: Result<T> };

const DEFAULT_PAIR: Pair = { send: "BTC", receive: "ETH" };
// Refusals whose message exchange-service writes for the Guest (guest-estimate spec): it names the limit or rule.
const AMOUNT_REFUSALS = new Set(["CSW-EXC-0008", "CSW-EXC-0009", "CSW-EXC-0010", "CSW-EXC-0011"]);

export function ExchangeForm({ requested = {}, debounceMs = 300 }: { requested?: RequestedPair; debounceMs?: number }) {
  const ids = useId();
  const [catalog, setCatalog] = useState<Catalog>({ state: "loading" });
  const [pair, setPair] = useState<Pair | null>(null);
  const [entered, setEntered] = useState<Entered>({ side: "SEND", text: "" });
  const [limits, setLimits] = useState<Answered<Limits> | null>(null);
  const [estimate, setEstimate] = useState<Answered<Estimate> | null>(null);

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
  const message = check && !check.ok ? check.message : answer && !answer.ok ? failureMessage(answer.failure) : null;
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

  const onAmount = (side: Side) => (event: ChangeEvent<HTMLInputElement>) =>
    setEntered({ side, text: event.target.value });

  const onSendAsset = (event: ChangeEvent<HTMLSelectElement>) =>
    setPair(withSend(catalog.pairs, pair, event.target.value as AssetCode));

  const onReceiveAsset = (event: ChangeEvent<HTMLSelectElement>) =>
    setPair({ send: pair.send, receive: event.target.value as AssetCode });

  const messageId = `${ids}-message`;
  const sides: { side: Side; title: string; code: AssetCode; codes: AssetCode[]; onAsset: typeof onSendAsset }[] = [
    { side: "SEND", title: "You send", code: pair.send, codes: sendCodes, onAsset: onSendAsset },
    { side: "RECEIVE", title: "You get", code: pair.receive, codes: receiveCodes, onAsset: onReceiveAsset },
  ];

  return (
    <form className="exchange-form" aria-label="Exchange" onSubmit={(event) => event.preventDefault()} noValidate>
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
    </form>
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

"use client";

import { useEffect, useState } from "react";

import type { Asset, AssetCode, Exchange } from "@/api/guest-api";
import { NetworkWarning } from "@/site/guest-warnings";

import { networkLabel } from "./asset-label";
import { CopyButton } from "./CopyButton";
import { QrCode } from "./QrCode";

// What a Guest needs to send their deposit: the amount, coin and network, and the Deposit Address, all from
// exchange-service's answer, with the time left until the deposit deadline. The status page shows it for Waiting.

export const THIS_EXCHANGE_ONLY =
  "This Deposit Address is for this Exchange only. Do not send to it again for another Exchange, and do not save it to reuse later.";
export const OFFICIAL_SITE =
  "Before you send, check that the address bar shows the crypto-swap site you meant to open, not a look-alike. A copy of this page could show its own Deposit Address.";
export const DEADLINE_PASSED = "The time to send has passed. Do not send coins to this Deposit Address.";

export function DepositInstructions({
  exchange,
  assets,
  now = Date.now,
}: {
  exchange: Exchange;
  assets: Asset[];
  now?: () => number;
}) {
  const [, setTick] = useState(0);
  const deadline = Date.parse(exchange.depositDeadline);
  const left = deadline - now();
  const running = left > 0;

  // Re-renders each second while time is left; the time itself is read from the clock on each render.
  useEffect(() => {
    if (!running) {
      return;
    }
    const timer = setInterval(() => setTick((tick) => tick + 1), 1000);
    return () => clearInterval(timer);
  }, [running]);

  const { value, asset } = exchange.sendAmount;
  const coin = assets.find((candidate) => candidate.code === asset);

  return (
    <section className="deposit" aria-labelledby="deposit-heading">
      <h2 id="deposit-heading">Send your deposit</h2>
      <dl className="deposit__details">
        <div>
          <dt>Amount to send</dt>
          <dd>
            <span className="deposit__value">{`${value} ${asset}`}</span>
            <CopyButton text={value} label="Copy amount" />
          </dd>
        </div>
        <div>
          <dt>Coin</dt>
          <dd>{asset}</dd>
        </div>
        <div>
          <dt>Network</dt>
          <dd>{coin ? networkLabel(coin) : unknownNetwork(asset)}</dd>
        </div>
        <div>
          <dt>Deposit Address</dt>
          <dd>
            <code className="deposit__value">{exchange.depositAddress}</code>
            <CopyButton text={exchange.depositAddress} label="Copy address" />
          </dd>
        </div>
        <div>
          <dt>You will probably receive</dt>
          <dd>{`${exchange.receiveAmount.value} ${exchange.receiveAmount.asset}`}</dd>
        </div>
        <div>
          <dt>Time left to send</dt>
          <dd>
            {running ? <span role="timer">{timeLeft(left)}</span> : <strong role="alert">{DEADLINE_PASSED}</strong>}
          </dd>
        </div>
      </dl>
      <QrCode text={exchange.depositAddress} label={`QR code of the Deposit Address ${exchange.depositAddress}`} />
      <p className="deposit__warning">{THIS_EXCHANGE_ONLY}</p>
      <NetworkWarning />
      <p className="deposit__warning">{OFFICIAL_SITE}</p>
    </section>
  );
}

// h:mm:ss, rounded up so the Guest is never shown more time than is left.
export function timeLeft(milliseconds: number): string {
  const seconds = Math.ceil(milliseconds / 1000);
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  const rest = seconds % 60;
  return `${hours}:${String(minutes).padStart(2, "0")}:${String(rest).padStart(2, "0")}`;
}

// An Asset the website was not told about has no network it can name: say so rather than guess one.
function unknownNetwork(asset: AssetCode): string {
  return `Not known for ${asset}. Do not send until the network is shown.`;
}

import type { Metadata } from "next";

import { ChecksNotice, NetworkWarning } from "@/site/guest-warnings";

export const metadata: Metadata = { title: "How it works | crypto-swap" };

export default function HowItWorksPage() {
  return (
    <main className="page prose">
      <h1>How it works</h1>
      <p>
        crypto-swap exchanges one coin for another and sends it to your own wallet. You do not open an account or keep a
        balance with us.
      </p>

      <h2>An Exchange, step by step</h2>
      <ol>
        <li>
          Pick the coin you send and the coin you get, from BTC, ETH, USDT (ERC-20) and USDC (ERC-20), and enter an
          amount. You see an Estimate of what you will receive, and the minimum and maximum for the pair.
        </li>
        <li>
          Give your Recipient Address, where the coins you get are sent. You can also give a Refund Address and an
          email.
        </li>
        <li>
          You get an Exchange ID, a private link to save and a Deposit Address for this Exchange only. Send the amount
          before the time shown with it runs out.
        </li>
        <li>
          We confirm the deposit, check it, exchange it on a Venue and send the coins to your Recipient Address. The
          status page shows each step, from Waiting to Finished, with the transaction hashes.
        </li>
      </ol>

      <h2>The Estimate is not a guarantee</h2>
      <p>
        Rates float, so the amount you receive can differ from the Estimate. If a fresh Estimate made just before your
        deposit is exchanged is worse than the one you saw by more than a set threshold, the Exchange waits for you to
        approve or decline it.
      </p>

      <h2>No sign-up does not mean no checks</h2>
      <ChecksNotice />

      <h2>Send on the network shown</h2>
      <NetworkWarning />

      <h2>If an Exchange cannot complete</h2>
      <p>
        We return your deposit to your Refund Address, less the network fee. If you gave none, the status page asks you
        for one.
      </p>
    </main>
  );
}

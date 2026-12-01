import type { Metadata } from "next";
import Link from "next/link";

import { ChecksNotice, NetworkWarning } from "@/site/guest-warnings";

export const metadata: Metadata = { title: "FAQ | crypto-swap" };

export default function FaqPage() {
  return (
    <main className="page prose">
      <h1>FAQ</h1>

      <h2>Do I need an account?</h2>
      <p>
        No. You need no account, password or email to create an Exchange. An email is optional; we use it only for
        notices about that Exchange.
      </p>

      <h2>Will I be checked even without an account?</h2>
      <ChecksNotice />

      <h2>Which coins can I exchange?</h2>
      <p>BTC on Bitcoin, ETH on Ethereum, and USDT and USDC on ERC-20, in any pair of two different coins.</p>

      <h2>Which network do I send on?</h2>
      <NetworkWarning />

      <h2>Will I receive exactly the Estimate?</h2>
      <p>
        Not exactly. Rates float, so the amount paid out can differ from the Estimate. If a fresh Estimate is worse than
        the one you saw by more than a set threshold, your Exchange waits for you to approve it or ask for a refund.
      </p>

      <h2>How long do I have to send my deposit?</h2>
      <p>The page with your Deposit Address shows how long you have. After that the Exchange shows Expired.</p>

      <h2>What if my Exchange cannot complete?</h2>
      <p>
        We return your deposit to your Refund Address, less the network fee. If you gave none, the status page asks you
        for one.
      </p>

      <h2>Can I share my Exchange ID?</h2>
      <p>
        Yes. The Exchange ID only shows the status of your Exchange. Keep your private link to yourself: it is what lets
        you approve a new Estimate or give a Refund Address.
      </p>

      <h2>How do I reach support?</h2>
      <p>
        By email, from the <Link href="/support">Support</Link> page. Quote your Exchange ID.
      </p>
    </main>
  );
}

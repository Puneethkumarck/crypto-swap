import type { Metadata } from "next";

import { SUPPORT_EMAIL } from "@/support/support-email";
import { SupportForm } from "@/support/SupportForm";

export const metadata: Metadata = { title: "Support | crypto-swap" };

export default function SupportPage() {
  return (
    <main className="page prose">
      <h1>Support</h1>
      <p>
        Write to us at <a href={`mailto:${SUPPORT_EMAIL}`}>{SUPPORT_EMAIL}</a>. Quote your Exchange ID when your message
        is about an Exchange. Never send your private link: support does not need it.
      </p>
      <p>
        The form below writes the message for you in your own mail app. Nothing is sent until you send it from there.
      </p>
      <SupportForm address={SUPPORT_EMAIL} />
    </main>
  );
}

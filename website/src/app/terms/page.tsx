import type { Metadata } from "next";

import { LegalPlaceholder } from "@/site/LegalPlaceholder";

export const metadata: Metadata = { title: "Terms of Service | crypto-swap" };

export default function TermsPage() {
  return <LegalPlaceholder title="Terms of Service" />;
}

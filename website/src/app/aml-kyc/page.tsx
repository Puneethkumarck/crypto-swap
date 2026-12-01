import type { Metadata } from "next";

import { LegalPlaceholder } from "@/site/LegalPlaceholder";

export const metadata: Metadata = { title: "AML/KYC policy | crypto-swap" };

export default function AmlKycPage() {
  return <LegalPlaceholder title="AML/KYC policy" />;
}

import type { Metadata } from "next";

import { LegalPlaceholder } from "@/site/LegalPlaceholder";

export const metadata: Metadata = { title: "Privacy Policy | crypto-swap" };

export default function PrivacyPage() {
  return <LegalPlaceholder title="Privacy Policy" />;
}

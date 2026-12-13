import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";

import { SiteFooter } from "@/site/SiteFooter";
import { SiteHeader } from "@/site/SiteHeader";

import { inter } from "./fonts";

import "./globals.css";

export const metadata: Metadata = {
  title: "crypto-swap",
  description: "Exchange crypto without an account.",
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
};

export default function RootLayout({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <html lang="en">
      <body className={inter.variable}>
        <SiteHeader />
        {children}
        <SiteFooter />
      </body>
    </html>
  );
}

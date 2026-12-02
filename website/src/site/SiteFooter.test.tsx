import { render, screen, within } from "@testing-library/react";

import { SiteFooter } from "./SiteFooter";

describe("SiteFooter", () => {
  const linksIn = (navigation: string) =>
    within(within(screen.getByRole("contentinfo")).getByRole("navigation", { name: navigation }))
      .getAllByRole("link")
      .map((link) => [link.textContent, link.getAttribute("href")]);

  it("links every information page", () => {
    render(<SiteFooter />);

    expect(linksIn("Information")).toEqual([
      ["How it works", "/how-it-works"],
      ["FAQ", "/faq"],
      ["Terms of Service", "/terms"],
      ["Privacy Policy", "/privacy"],
      ["AML/KYC policy", "/aml-kyc"],
      ["Support", "/support"],
    ]);
  });

  it("links the tracker", () => {
    render(<SiteFooter />);

    expect(linksIn("Your Exchanges")).toEqual([["Track an Exchange", "/track"]]);
  });

  it("holds no other link", () => {
    render(<SiteFooter />);

    expect(within(screen.getByRole("contentinfo")).getAllByRole("link")).toHaveLength(7);
  });
});

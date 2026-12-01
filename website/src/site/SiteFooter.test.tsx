import { render, screen, within } from "@testing-library/react";

import { SiteFooter } from "./SiteFooter";

describe("SiteFooter", () => {
  it("links every information page", () => {
    render(<SiteFooter />);

    const footer = screen.getByRole("contentinfo");
    const links = within(footer)
      .getAllByRole("link")
      .map((link) => [link.textContent, link.getAttribute("href")]);
    expect(links).toEqual([
      ["How it works", "/how-it-works"],
      ["FAQ", "/faq"],
      ["Terms of Service", "/terms"],
      ["Privacy Policy", "/privacy"],
      ["AML/KYC policy", "/aml-kyc"],
      ["Support", "/support"],
    ]);
  });
});

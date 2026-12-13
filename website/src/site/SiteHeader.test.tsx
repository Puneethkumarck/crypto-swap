import { render, screen, within } from "@testing-library/react";

import { SiteHeader } from "./SiteHeader";

describe("SiteHeader", () => {
  it("links the home page from the crypto-swap wordmark", () => {
    render(<SiteHeader />);

    const link = within(screen.getByRole("banner")).getByRole("link");
    expect(link).toHaveAccessibleName("crypto-swap");
    expect(link).toHaveAttribute("href", "/");
  });

  it("is text, not an image or a heading", () => {
    render(<SiteHeader />);

    const header = screen.getByRole("banner");
    expect(within(header).queryByRole("heading")).toBeNull();
    expect(within(header).queryByRole("img")).toBeNull();
  });
});

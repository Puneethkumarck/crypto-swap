import { render, screen } from "@testing-library/react";

import FaqPage from "./page";

describe("FaqPage", () => {
  beforeEach(() => {
    render(<FaqPage />);
  });

  it("is headed FAQ", () => {
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("FAQ");
  });

  it("answers that no sign-up does not mean no checks", () => {
    expect(
      screen.getByRole("heading", { level: 2, name: "Will I be checked even without an account?" }),
    ).toBeInTheDocument();
    expect(
      screen.getByText(/^No sign-up does not mean no checks\. We screen every Recipient Address and every deposit/),
    ).toBeInTheDocument();
  });

  it("answers that the deposit goes only on the network shown", () => {
    expect(screen.getByRole("heading", { level: 2, name: "Which network do I send on?" })).toBeInTheDocument();
    expect(
      screen.getByText(/^Send your deposit only on the network shown with the Deposit Address/),
    ).toBeInTheDocument();
  });

  it("points to the Support page", () => {
    expect(screen.getByRole("link", { name: "Support" })).toHaveAttribute("href", "/support");
  });
});

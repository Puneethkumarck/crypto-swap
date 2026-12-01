import { render, screen } from "@testing-library/react";

import HowItWorksPage from "./page";

describe("HowItWorksPage", () => {
  beforeEach(() => {
    render(<HowItWorksPage />);
  });

  it("is headed How it works and walks through an Exchange", () => {
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("How it works");
    expect(screen.getByRole("heading", { level: 2, name: "An Exchange, step by step" })).toBeInTheDocument();
  });

  it("says that no sign-up does not mean no checks", () => {
    expect(
      screen.getByText(/^No sign-up does not mean no checks\. We screen every Recipient Address and every deposit/),
    ).toBeInTheDocument();
  });

  it("says to send the deposit only on the network shown", () => {
    expect(
      screen.getByText(/^Send your deposit only on the network shown with the Deposit Address/),
    ).toBeInTheDocument();
  });
});

import { fireEvent, render, screen } from "@testing-library/react";

import { SupportForm } from "./SupportForm";

const EXCHANGE_ID = "7f0c2a4e-1b9d-4c3e-8a5f-2d6b9e0c1a7b";

describe("SupportForm", () => {
  const fetch = vi.fn();
  const openMailto = vi.fn();

  beforeEach(() => {
    vi.stubGlobal("fetch", fetch);
    render(<SupportForm address="help@example.org" openMailto={openMailto} />);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.clearAllMocks();
  });

  const messageField = () => screen.getByRole("textbox", { name: "Message" });
  const exchangeIdField = () => screen.getByRole("textbox", { name: "Exchange ID (optional)" });
  const send = () => fireEvent.click(screen.getByRole("button", { name: "Open in my mail app" }));

  it("opens a mail to support with the message and the Exchange ID", () => {
    fireEvent.change(messageField(), { target: { value: "My deposit has not arrived" } });
    fireEvent.change(exchangeIdField(), { target: { value: EXCHANGE_ID } });

    send();

    expect(openMailto).toHaveBeenCalledExactlyOnceWith(
      `mailto:help@example.org?subject=Exchange%20${EXCHANGE_ID}` +
        `&body=My%20deposit%20has%20not%20arrived%0D%0A%0D%0AExchange%20ID%3A%20${EXCHANGE_ID}`,
    );
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("opens a support request without an Exchange ID", () => {
    fireEvent.change(messageField(), { target: { value: "Which coins?" } });

    send();

    expect(openMailto).toHaveBeenCalledExactlyOnceWith(
      "mailto:help@example.org?subject=Support%20request&body=Which%20coins%3F",
    );
  });

  it("asks for a message, keeps the Exchange ID and opens nothing when the message is blank", () => {
    fireEvent.change(exchangeIdField(), { target: { value: EXCHANGE_ID } });
    fireEvent.change(messageField(), { target: { value: "   " } });

    send();

    expect(screen.getByRole("alert")).toHaveTextContent("Write a message for support.");
    expect(messageField()).toHaveAttribute("aria-invalid", "true");
    expect(messageField()).toHaveAccessibleDescription("Write a message for support.");
    expect(exchangeIdField()).toHaveValue(EXCHANGE_ID);
    expect(openMailto).not.toHaveBeenCalled();
  });

  it("clears the request for a message once one is sent", () => {
    send();
    fireEvent.change(messageField(), { target: { value: "Hello" } });

    send();

    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    expect(openMailto).toHaveBeenCalledOnce();
  });

  it("calls no backend route", () => {
    fireEvent.change(messageField(), { target: { value: "Hello" } });

    send();

    expect(fetch).not.toHaveBeenCalled();
  });
});

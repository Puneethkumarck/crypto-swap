import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";

import { estimateBody, fakeExchangeService } from "@/test/fake-exchange-service";

import { MESSAGES } from "./details";
import {
  ADDRESS_CAUSES,
  EMAIL_NOTICE,
  ESTIMATE_NEEDED,
  ExchangeForm,
  type CreationErrors,
  type Draft,
} from "./ExchangeForm";
import { CAMERA_UNAVAILABLE, type Scan } from "./QrScanner";

describe("ExchangeForm details", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    service.on("/v1/guest/estimates", () => ({
      status: 200,
      body: estimateBody("BTC", "ETH", "SEND", "0.5", "9.93905"),
    }));
    vi.stubGlobal("fetch", service.fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  async function openForm(props: { onReview?: (draft: Draft) => void; errors?: CreationErrors; scan?: Scan } = {}) {
    const view = render(<ExchangeForm debounceMs={0} {...props} />);
    await screen.findByRole("form", { name: "Exchange" });
    return view;
  }

  const field = (name: string) => screen.getByRole<HTMLInputElement>("textbox", { name });
  const recipient = () => field("Recipient Address");
  const refund = () => field("Refund Address (optional)");
  const email = () => field("Email (optional)");
  const sendAmount = () => field("Amount to send");
  const type = (input: HTMLInputElement, text: string) => fireEvent.change(input, { target: { value: text } });
  const review = () => fireEvent.click(screen.getByRole("button", { name: "Review" }));
  const descriptionOf = (input: HTMLInputElement) =>
    (input.getAttribute("aria-describedby") ?? "")
      .split(" ")
      .map((id) => document.getElementById(id)?.textContent ?? "")
      .join(" ");

  async function enterAmount() {
    type(sendAmount(), "0.5");
    await waitFor(() => expect(field("Amount to get").value).toBe("9.93905"));
  }

  it("asks for a Recipient Address, an optional Refund Address and an optional email", async () => {
    await openForm();

    expect(recipient()).toBeInTheDocument();
    expect(refund()).toBeInTheDocument();
    expect(email()).toBeInTheDocument();
    expect(descriptionOf(email())).toContain(EMAIL_NOTICE);
    expect(EMAIL_NOTICE).toBe("Optional. We use it only for notices about this Exchange.");
    expect(screen.getByRole("button", { name: "Review" })).toBeInTheDocument();
  });

  it("removes spaces and line breaks around a pasted address", async () => {
    await openForm();

    type(recipient(), " bc1qrecipient \n");

    expect(recipient().value).toBe("bc1qrecipient");
  });

  it("puts a scanned address in the Recipient Address field", async () => {
    await openForm({
      scan: () => Promise.resolve("ethereum:0xTokenContract@1/transfer?address=0xRecipient&uint256=1"),
    });

    fireEvent.click(screen.getByRole("button", { name: "Scan QR code" }));

    await waitFor(() => expect(recipient().value).toBe("0xRecipient"));
  });

  it("says to paste the address when the camera cannot be used, and still takes a typed one", async () => {
    await openForm({ scan: () => Promise.reject(new Error("No camera")) });

    fireEvent.click(screen.getByRole("button", { name: "Scan QR code" }));
    await screen.findByText(CAMERA_UNAVAILABLE);
    type(recipient(), "0xRecipient");

    expect(recipient().value).toBe("0xRecipient");
  });

  it("hands up the whole draft on Review", async () => {
    const onReview = vi.fn();
    await openForm({ onReview });
    await enterAmount();
    type(recipient(), "0xRecipient");
    type(refund(), "bc1qrefund");
    type(email(), " guest@example.com ");

    review();

    expect(onReview).toHaveBeenCalledTimes(1);
    const draft = onReview.mock.calls[0]?.[0] as Draft;
    expect({ ...draft, assets: draft.assets.length }).toEqual({
      pair: { send: "BTC", receive: "ETH" },
      side: "SEND",
      amount: "0.5",
      estimate: {
        side: "SEND",
        sendAmount: { value: "0.5", asset: "BTC" },
        receiveAmount: { value: "9.93905", asset: "ETH" },
        minimum: { value: "0.00010061", asset: "BTC" },
        maximum: { value: "100", asset: "BTC" },
      },
      recipientAddress: "0xRecipient",
      refundAddress: "bc1qrefund",
      email: "guest@example.com",
      assets: 4,
    });
  });

  it("needs a Recipient Address", async () => {
    const onReview = vi.fn();
    await openForm({ onReview });
    await enterAmount();

    review();

    expect(descriptionOf(recipient())).toContain(MESSAGES.recipientMissing);
    expect(onReview).not.toHaveBeenCalled();
  });

  it("needs an amount with an Estimate", async () => {
    const onReview = vi.fn();
    await openForm({ onReview });
    type(recipient(), "0xRecipient");

    review();

    expect(screen.getByRole("alert")).toHaveTextContent(ESTIMATE_NEEDED);
    expect(onReview).not.toHaveBeenCalled();
  });

  it("refuses an address longer than 128 characters and keeps it", async () => {
    const onReview = vi.fn();
    const long = "a".repeat(129);
    await openForm({ onReview });
    await enterAmount();
    type(recipient(), "0xRecipient");
    type(refund(), long);

    review();

    expect(descriptionOf(refund())).toContain(MESSAGES.addressTooLong);
    expect(refund().value).toBe(long);
    expect(onReview).not.toHaveBeenCalled();
  });

  it("refuses an email that is not an email address and keeps it", async () => {
    const onReview = vi.fn();
    await openForm({ onReview });
    await enterAmount();
    type(recipient(), "0xRecipient");
    type(email(), "guest.example.com");

    review();

    expect(descriptionOf(email())).toContain(MESSAGES.notAnEmail);
    expect(email().value).toBe("guest.example.com");
    expect(onReview).not.toHaveBeenCalled();
  });

  describe("refusals of the creation", () => {
    const INVALID =
      "The Recipient Address is not a valid ETH address: it does not have the format of an address on the Ethereum network";

    it("shows an invalid address beside its field with the common causes", async () => {
      await openForm({ errors: { fields: { recipientAddress: { message: INVALID, causes: true } } } });

      const description = descriptionOf(recipient());
      expect(description).toContain(INVALID);
      ADDRESS_CAUSES.forEach((cause) => expect(description).toContain(cause));
    });

    it("forgets a field's refusal once the Guest changes the field", async () => {
      await openForm({ errors: { fields: { recipientAddress: { message: INVALID, causes: true } } } });

      type(recipient(), "0xOther");

      expect(descriptionOf(recipient())).not.toContain(INVALID);
    });

    it("shows a refused amount beside the amount", async () => {
      const BELOW = "The amount to send is below the minimum of 0.00010061 BTC";
      const { rerender } = await openForm();
      await enterAmount();

      rerender(<ExchangeForm debounceMs={0} errors={{ fields: { amount: { message: BELOW } } }} />);

      expect(descriptionOf(sendAmount())).toContain(BELOW);
      expect(sendAmount().value).toBe("0.5");
    });

    it("shows a refusal of the whole Exchange beside the Review button", async () => {
      await openForm({ errors: { form: "The Exchange could not be created." } });

      const button = screen.getByRole("button", { name: "Review" });
      expect(within(button.parentElement as HTMLElement).getByRole("alert")).toHaveTextContent(
        "The Exchange could not be created.",
      );
    });
  });
});

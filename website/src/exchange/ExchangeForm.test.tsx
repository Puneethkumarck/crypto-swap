import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";

import { apiError, estimateBody, fakeExchangeService, limitsBody, type FakeAnswer } from "@/test/fake-exchange-service";

import { ExchangeForm, type RequestedPair } from "./ExchangeForm";

const NOT_A_POSITIVE_NUMBER = "The amount must be a positive number such as 0.5";

describe("ExchangeForm", () => {
  let service: ReturnType<typeof fakeExchangeService>;

  beforeEach(() => {
    service = fakeExchangeService();
    vi.stubGlobal("fetch", service.fetch);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  async function openForm(requested?: RequestedPair) {
    render(<ExchangeForm requested={requested} debounceMs={0} />);
    await screen.findByRole("form", { name: "Exchange" });
  }

  const sendAmount = () => screen.getByRole<HTMLInputElement>("textbox", { name: "Amount to send" });
  const receiveAmount = () => screen.getByRole<HTMLInputElement>("textbox", { name: "Amount to get" });
  const sendCoin = () => screen.getByRole<HTMLSelectElement>("combobox", { name: "Coin to send" });
  const receiveCoin = () => screen.getByRole<HTMLSelectElement>("combobox", { name: "Coin to get" });
  const optionLabels = (select: HTMLSelectElement) =>
    within(select)
      .getAllByRole("option")
      .map((option) => option.textContent);
  const type = (input: HTMLInputElement, text: string) => fireEvent.change(input, { target: { value: text } });

  describe("Assets", () => {
    it("labels every Asset with its network", async () => {
      await openForm();

      expect(optionLabels(sendCoin())).toEqual([
        "BTC on Bitcoin",
        "ETH on Ethereum",
        "USDT on ERC-20",
        "USDC on ERC-20",
      ]);
    });

    it("offers on the receive side only the Assets listed with the send Asset", async () => {
      service.on("/v1/guest/pairs", () => ({
        status: 200,
        body: [
          { send: "BTC", receive: "ETH" },
          { send: "BTC", receive: "USDC" },
          { send: "ETH", receive: "BTC" },
        ],
      }));

      await openForm();

      expect(optionLabels(receiveCoin())).toEqual(["ETH on Ethereum", "USDC on ERC-20"]);
    });

    it("offers no pair naming an Asset exchange-service did not list", async () => {
      service.on("/v1/guest/assets", () => ({
        status: 200,
        body: [
          { asset: "BTC", network: "BITCOIN", decimals: 8 },
          { asset: "ETH", network: "ETHEREUM", decimals: 18 },
        ],
      }));

      await openForm();

      expect(optionLabels(sendCoin())).toEqual(["BTC on Bitcoin", "ETH on Ethereum"]);
      expect(optionLabels(receiveCoin())).toEqual(["ETH on Ethereum"]);
    });

    it("swaps the pair when the Guest picks the receive Asset to send", async () => {
      await openForm();

      fireEvent.change(sendCoin(), { target: { value: "ETH" } });

      expect([sendCoin().value, receiveCoin().value]).toEqual(["ETH", "BTC"]);
    });

    it("says the exchange is not available when the Assets cannot be loaded", async () => {
      service.on("/v1/guest/assets", () => "no answer");

      render(<ExchangeForm debounceMs={0} />);

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "The exchange is not available right now. Try again later.",
      );
      expect(screen.queryByRole("combobox")).not.toBeInTheDocument();
    });
  });

  describe("limits", () => {
    it("shows the chosen pair's minimum and maximum", async () => {
      await openForm();

      expect(await screen.findByText("0.00010061 BTC")).toBeInTheDocument();
      expect(screen.getByText("100 BTC")).toBeInTheDocument();
    });

    it("asks for the new pair's limits when the pair changes", async () => {
      service.on("/v1/guest/limits", (query) => ({
        status: 200,
        body: limitsBody(query.get("send") ?? "", query.get("receive") ?? "", "0.002", "1500"),
      }));
      await openForm();

      fireEvent.change(sendCoin(), { target: { value: "ETH" } });

      expect(await screen.findByText("0.002 ETH")).toBeInTheDocument();
      expect(screen.getByText("1500 ETH")).toBeInTheDocument();
      expect(service.requestsTo("/v1/guest/limits").map((url) => url.search)).toEqual([
        "?send=BTC&receive=ETH",
        "?send=ETH&receive=BTC",
      ]);
    });

    it("says the pair is not available when its limits are not", async () => {
      service.on("/v1/guest/limits", () => apiError(503, "CSW-EXC-0012", "The Venue is unavailable"));

      await openForm();

      expect(await screen.findByText("This pair is not available right now. Try again later.")).toBeInTheDocument();
    });
  });

  describe("Estimate", () => {
    it("shows the Estimate for an amount to send", async () => {
      service.on("/v1/guest/estimates", () => ({
        status: 200,
        body: estimateBody("BTC", "ETH", "SEND", "0.5", "9.93905"),
      }));
      await openForm();

      type(sendAmount(), "0.5");

      await waitFor(() => expect(receiveAmount().value).toBe("9.93905"));
      expect(service.requestsTo("/v1/guest/estimates")[0]?.search).toBe("?send=BTC&receive=ETH&side=SEND&amount=0.5");
    });

    it("shows the amount to send for an amount to receive", async () => {
      service.on("/v1/guest/estimates", () => ({
        status: 200,
        body: estimateBody("BTC", "ETH", "RECEIVE", "0.50306588", "10"),
      }));
      await openForm();

      type(receiveAmount(), "10");

      await waitFor(() => expect(sendAmount().value).toBe("0.50306588"));
      expect(receiveAmount().value).toBe("10");
      expect(service.requestsTo("/v1/guest/estimates")[0]?.search).toBe("?send=BTC&receive=ETH&side=RECEIVE&amount=10");
    });

    it("asks again for the same amount and side when the pair changes", async () => {
      service.on("/v1/guest/estimates", (query) => ({
        status: 200,
        body: estimateBody(query.get("send") ?? "", query.get("receive") ?? "", "SEND", "0.5", "1"),
      }));
      await openForm();
      type(sendAmount(), "0.5");
      await waitFor(() => expect(service.requestsTo("/v1/guest/estimates")).toHaveLength(1));

      fireEvent.change(receiveCoin(), { target: { value: "USDT" } });

      await waitFor(() =>
        expect(service.requestsTo("/v1/guest/estimates").map((url) => url.search)).toEqual([
          "?send=BTC&receive=ETH&side=SEND&amount=0.5",
          "?send=BTC&receive=USDT&side=SEND&amount=0.5",
        ]),
      );
    });

    it("shows only the Estimate for the latest amount when answers arrive out of order", async () => {
      let answerFirst: (answer: FakeAnswer) => void = () => {};
      service.on("/v1/guest/estimates", (query) =>
        query.get("amount") === "1"
          ? new Promise<FakeAnswer>((resolve) => {
              answerFirst = resolve;
            })
          : { status: 200, body: estimateBody("BTC", "ETH", "SEND", "2", "39.8") },
      );
      await openForm();
      type(sendAmount(), "1");
      await waitFor(() => expect(service.requestsTo("/v1/guest/estimates")).toHaveLength(1));

      type(sendAmount(), "2");
      await waitFor(() => expect(receiveAmount().value).toBe("39.8"));
      answerFirst({ status: 200, body: estimateBody("BTC", "ETH", "SEND", "1", "19.9") });

      await new Promise((resolve) => setTimeout(resolve, 10));
      expect(receiveAmount().value).toBe("39.8");
    });
  });

  describe("refused amounts", () => {
    it("refuses more decimal places than the Asset allows without asking exchange-service", async () => {
      await openForm();

      type(sendAmount(), "0.123456789");

      expect(await screen.findByRole("alert")).toHaveTextContent("BTC allows at most 8 decimal places");
      expect(sendAmount().value).toBe("0.123456789");
      expect(sendAmount()).toHaveAttribute("aria-invalid", "true");
      expect(receiveAmount().value).toBe("");
      expect(service.requestsTo("/v1/guest/estimates")).toEqual([]);
    });

    it("counts the decimals of the receive Asset on the receive side", async () => {
      await openForm({ send: "ETH", receive: "USDT" });

      type(receiveAmount(), "1.0000001");

      expect(await screen.findByRole("alert")).toHaveTextContent("USDT allows at most 6 decimal places");
    });

    it("asks for an Estimate when the extra decimals are trailing zeros", async () => {
      await openForm();

      type(sendAmount(), "0.5000000000");

      await waitFor(() => expect(service.requestsTo("/v1/guest/estimates")).toHaveLength(1));
    });

    it.each(["0", "abc", "1e-3", "1,5", ".5", "1."])(
      "refuses %j as not a positive number, keeping what was typed",
      async (text) => {
        await openForm();

        type(sendAmount(), text);

        expect(await screen.findByRole("alert")).toHaveTextContent(NOT_A_POSITIVE_NUMBER);
        expect(sendAmount().value).toBe(text);
        expect(service.requestsTo("/v1/guest/estimates")).toEqual([]);
      },
    );

    it("shows exchange-service's message for an amount below the minimum", async () => {
      service.on("/v1/guest/estimates", () =>
        apiError(400, "CSW-EXC-0010", "The amount to send is below the minimum of 0.00010061 BTC"),
      );
      await openForm();

      type(sendAmount(), "0.0001");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "The amount to send is below the minimum of 0.00010061 BTC",
      );
      expect(sendAmount().value).toBe("0.0001");
      expect(receiveAmount().value).toBe("");
    });

    it("shows exchange-service's message beside the receive field for an amount above the maximum", async () => {
      service.on("/v1/guest/estimates", () =>
        apiError(400, "CSW-EXC-0011", "The amount to send is above the maximum of 100 BTC"),
      );
      await openForm();

      type(receiveAmount(), "2000");

      expect(await screen.findByRole("alert")).toHaveTextContent("The amount to send is above the maximum of 100 BTC");
      expect(receiveAmount()).toHaveAttribute("aria-invalid", "true");
      expect(receiveAmount().value).toBe("2000");
      expect(sendAmount().value).toBe("");
    });

    it("says the Estimate is not available when the Venue is not", async () => {
      service.on("/v1/guest/estimates", () => apiError(503, "CSW-EXC-0012", "The Venue is unavailable"));
      await openForm();

      type(sendAmount(), "0.5");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "The Estimate is not available right now. Try again later.",
      );
      expect(sendAmount().value).toBe("0.5");
    });

    it("says the Estimate could not be worked out on any other failure", async () => {
      service.on("/v1/guest/estimates", () => apiError(400, "CSW-EXC-0007", "The pair is not supported"));
      await openForm();

      type(sendAmount(), "0.5");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "The Estimate could not be worked out. Try again later.",
      );
    });

    it("says the Estimate could not be worked out when exchange-service answers not found", async () => {
      service.on("/v1/guest/estimates", () => apiError(404, "CSW-EXC-0004", "Not Found"));
      await openForm();

      type(sendAmount(), "0.5");

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "The Estimate could not be worked out. Try again later.",
      );
    });

    it("shows no message and no Estimate once the field is emptied", async () => {
      await openForm();
      type(sendAmount(), "abc");
      await screen.findByRole("alert");

      type(sendAmount(), "");

      expect(screen.queryByRole("alert")).not.toBeInTheDocument();
      expect(receiveAmount().value).toBe("");
    });
  });

  describe("notice", () => {
    it("says the Estimate is not a guarantee and shows no fee", async () => {
      service.on("/v1/guest/estimates", () => ({
        status: 200,
        body: estimateBody("BTC", "ETH", "SEND", "0.5", "9.93905"),
      }));
      await openForm();
      type(sendAmount(), "0.5");
      await waitFor(() => expect(receiveAmount().value).toBe("9.93905"));

      expect(
        screen.getByText(
          "The Estimate is not a guarantee. Rates float, so the amount you receive is set when your deposit is exchanged and can be higher or lower than shown.",
        ),
      ).toBeInTheDocument();
      expect(document.body.textContent).not.toMatch(/fee/i);
    });
  });

  describe("pair link", () => {
    it("opens with the pair the link names", async () => {
      await openForm({ send: "USDT", receive: "BTC" });

      expect([sendCoin().value, receiveCoin().value]).toEqual(["USDT", "BTC"]);
    });

    it.each([{ send: "ETH", receive: "ETH" }, { send: "DOGE", receive: "BTC" }, { send: "BTC" }, {}])(
      "opens with BTC to ETH for the link %o",
      async (requested) => {
        await openForm(requested);

        expect([sendCoin().value, receiveCoin().value]).toEqual(["BTC", "ETH"]);
      },
    );
  });
});

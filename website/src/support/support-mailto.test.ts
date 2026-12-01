import { supportMailto } from "./support-mailto";

const EXCHANGE_ID = "7f0c2a4e-1b9d-4c3e-8a5f-2d6b9e0c1a7b";

describe("supportMailto", () => {
  it("puts the Exchange ID in the subject and after the message in the body", () => {
    const link = supportMailto("help@example.org", { message: "My deposit has not arrived", exchangeId: EXCHANGE_ID });

    expect(link).toBe(
      `mailto:help@example.org?subject=Exchange%20${EXCHANGE_ID}` +
        `&body=My%20deposit%20has%20not%20arrived%0D%0A%0D%0AExchange%20ID%3A%20${EXCHANGE_ID}`,
    );
  });

  it("trims the Exchange ID", () => {
    const link = supportMailto("help@example.org", { message: "Hi", exchangeId: `  ${EXCHANGE_ID} ` });

    expect(link).toBe(
      `mailto:help@example.org?subject=Exchange%20${EXCHANGE_ID}&body=Hi%0D%0A%0D%0AExchange%20ID%3A%20${EXCHANGE_ID}`,
    );
  });

  it("asks for support in the subject and sends only the message without an Exchange ID", () => {
    const link = supportMailto("help@example.org", { message: "Which coins?", exchangeId: " " });

    expect(link).toBe("mailto:help@example.org?subject=Support%20request&body=Which%20coins%3F");
  });

  it("encodes characters that would end a parameter or the link, and non-ASCII text", () => {
    const link = supportMailto("help@example.org", { message: "a&b=c?d#e+f ü", exchangeId: "" });

    expect(link).toBe("mailto:help@example.org?subject=Support%20request&body=a%26b%3Dc%3Fd%23e%2Bf%20%C3%BC");
  });

  it("writes the message's line breaks as CRLF", () => {
    const link = supportMailto("help@example.org", { message: "one\ntwo\r\nthree", exchangeId: "" });

    expect(link).toBe("mailto:help@example.org?subject=Support%20request&body=one%0D%0Atwo%0D%0Athree");
  });

  it("replaces a lone surrogate, such as half an emoji from a cut paste, rather than failing to encode it", () => {
    const link = supportMailto("help@example.org", { message: "hi \uD83D", exchangeId: "\uDE00" });

    expect(link).toBe(
      "mailto:help@example.org?subject=Exchange%20%EF%BF%BD&body=hi%20%EF%BF%BD%0D%0A%0D%0AExchange%20ID%3A%20%EF%BF%BD",
    );
  });

  it("keeps a whole emoji", () => {
    const link = supportMailto("help@example.org", { message: "thanks 😀", exchangeId: "" });

    expect(link).toBe("mailto:help@example.org?subject=Support%20request&body=thanks%20%F0%9F%98%80");
  });
});

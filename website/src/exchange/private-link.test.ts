import { EXCHANGE_ID } from "@/test/fake-exchange-service";

import { parseTrackerEntry, privateLinkPath, secretFromFragment } from "./private-link";

const SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";

describe("privateLinkPath", () => {
  it("carries the secret in the fragment of the status page path", () => {
    expect(privateLinkPath(EXCHANGE_ID, SECRET)).toBe(`/exchanges/${EXCHANGE_ID}#secret=${SECRET}`);
  });
});

describe("secretFromFragment", () => {
  it("reads a well-formed secret", () => {
    expect(secretFromFragment(`#secret=${SECRET}`)).toBe(SECRET);
  });

  it.each([
    ["no fragment", ""],
    ["an empty secret", "#secret="],
    ["a short secret", "#secret=abc"],
    ["a long secret", `#secret=${SECRET}A`],
    ["characters base64url does not use", `#secret=${SECRET.slice(0, 42)}+`],
    ["another key", `#token=${SECRET}`],
    ["a secret after other text", `#x&secret=${SECRET}`],
  ])("finds no secret in %s", (_case, fragment) => {
    expect(secretFromFragment(fragment)).toBeNull();
  });
});

describe("parseTrackerEntry", () => {
  it("opens an Exchange ID, trimmed of spaces and line breaks", () => {
    expect(parseTrackerEntry(` ${EXCHANGE_ID}\n`)).toBe(`/exchanges/${EXCHANGE_ID}`);
  });

  it("opens an Exchange ID in upper case as entered", () => {
    expect(parseTrackerEntry(EXCHANGE_ID.toUpperCase())).toBe(`/exchanges/${EXCHANGE_ID.toUpperCase()}`);
  });

  it("opens a private link from any origin on this one, with its secret", () => {
    expect(parseTrackerEntry(`https://crypto-swap.example/exchanges/${EXCHANGE_ID}#secret=${SECRET}`)).toBe(
      `/exchanges/${EXCHANGE_ID}#secret=${SECRET}`,
    );
  });

  it("opens a status page address without a secret", () => {
    expect(parseTrackerEntry(`https://crypto-swap.example/exchanges/${EXCHANGE_ID}/`)).toBe(
      `/exchanges/${EXCHANGE_ID}`,
    );
  });

  it("opens a link whose secret is malformed without it", () => {
    expect(parseTrackerEntry(`https://crypto-swap.example/exchanges/${EXCHANGE_ID}#secret=abc`)).toBe(
      `/exchanges/${EXCHANGE_ID}`,
    );
  });

  it.each([
    ["an empty entry", "   "],
    ["text", "abc"],
    ["a link to another page", "https://crypto-swap.example/faq"],
    ["a link to an Exchange ID that is not a UUID", "https://crypto-swap.example/exchanges/abc"],
    ["a link with a deeper path", `https://crypto-swap.example/exchanges/${EXCHANGE_ID}/more`],
  ])("refuses %s", (_case, entry) => {
    expect(parseTrackerEntry(entry)).toBeNull();
  });
});

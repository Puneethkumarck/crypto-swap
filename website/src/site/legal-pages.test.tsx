import { render, screen } from "@testing-library/react";
import type { ComponentType } from "react";

import AmlKycPage from "@/app/aml-kyc/page";
import PrivacyPage from "@/app/privacy/page";
import TermsPage from "@/app/terms/page";

const LEGAL_PAGES: [string, ComponentType][] = [
  ["Terms of Service", TermsPage],
  ["Privacy Policy", PrivacyPage],
  ["AML/KYC policy", AmlKycPage],
];

describe.each(LEGAL_PAGES)("the %s page", (title, Page) => {
  beforeEach(() => {
    render(<Page />);
  });

  it("is headed with its title", () => {
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent(title);
  });

  it("marks its text as a placeholder, above the text", () => {
    const note = screen.getByRole("note");
    expect(note).toHaveTextContent(
      "Placeholder text. This is not the document in force; the final text will replace it.",
    );
    const text = screen.getAllByText(/^\[Placeholder\]/);
    expect(text).toHaveLength(2);
    expect(text.every((paragraph) => note.compareDocumentPosition(paragraph) & Node.DOCUMENT_POSITION_FOLLOWING)).toBe(
      true,
    );
  });
});

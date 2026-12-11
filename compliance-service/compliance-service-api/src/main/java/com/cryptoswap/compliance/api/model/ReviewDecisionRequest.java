package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.DepositScreeningRequest.TRIMMED;
import static com.cryptoswap.compliance.api.model.DepositScreeningRequest.TRIMMED_MESSAGE;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true)
@DepositReferenceFitsOutcome
public record ReviewDecisionRequest(
  @NotNull ReviewOutcome outcome,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) @Pattern(regexp = WELL_FORMED, message = WELL_FORMED_MESSAGE) String operator,
  @Nullable @Size(max = 128) @Pattern(regexp = NOT_BLANK, message = NOT_BLANK_MESSAGE) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) @Pattern(regexp = WELL_FORMED, message = WELL_FORMED_MESSAGE) String depositReference) {

  static final String WELL_FORMED = "\\P{Cs}*";
  static final String WELL_FORMED_MESSAGE = "must be well-formed Unicode";
  static final String NOT_BLANK = "(?s).*\\S.*";
  static final String NOT_BLANK_MESSAGE = "must not be blank";

  public ReviewDecisionRequest(ReviewOutcome outcome, String operator) {
    this(outcome, operator, null);
  }
}

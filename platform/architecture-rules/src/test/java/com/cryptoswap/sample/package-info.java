/**
 * A stand-in service base package for the rules' own tests. Classes named {@code Violating...} break one rule on
 * purpose; the tests assert that the rule rejects them, so a rule that stops detecting fails the build.
 */
package com.cryptoswap.sample;

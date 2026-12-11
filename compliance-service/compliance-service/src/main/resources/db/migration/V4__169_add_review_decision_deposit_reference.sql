-- #169: a review decision may name the deposit it decides, by that deposit's screening reference, so that two
-- decisions on one Exchange can be told apart. A decision on the Exchange's own deposit (#38) names none.
ALTER TABLE review_decision
  ADD COLUMN deposit_reference VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NULL AFTER outcome;

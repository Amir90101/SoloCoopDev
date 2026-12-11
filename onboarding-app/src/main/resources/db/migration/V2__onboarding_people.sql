-- V2: who takes part in an onboarding. V1 is never edited; this is a new migration.
-- All columns are optional, so rows created before V2 (and old API clients) stay valid.
ALTER TABLE onboarding
    ADD COLUMN new_hire_name text CHECK (char_length(new_hire_name) <= 120),
    ADD COLUMN position      text CHECK (char_length(position) <= 120),
    ADD COLUMN department    text CHECK (char_length(department) <= 120),
    ADD COLUMN start_date    date,
    ADD COLUMN mentor        text CHECK (char_length(mentor) <= 120),
    ADD COLUMN it_contact    text CHECK (char_length(it_contact) <= 120);

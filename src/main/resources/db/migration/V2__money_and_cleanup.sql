-- Store the prize as an exact decimal amount instead of a binary floating-point number.
ALTER TABLE hackathons ALTER COLUMN prize TYPE NUMERIC(12, 2);

-- Team membership is tracked only in team_members; users.team_id was written but never read.
ALTER TABLE users DROP COLUMN team_id;

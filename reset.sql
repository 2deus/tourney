-- Back to the starting state. Run inside tourneydb (USE tourneydb;).
-- The tests run this same file on an in-memory H2 database (application-test.properties),
-- so every statement here must work on both MySQL and H2.

-- children before parents: a table can only be dropped once nothing points at it
DROP TABLE IF EXISTS signup;
DROP TABLE IF EXISTS event;
DROP TABLE IF EXISTS app_user;

-- accounts. password_hash holds a BCrypt hash (60 characters), never the password
CREATE TABLE app_user (
    id             BIGINT       AUTO_INCREMENT PRIMARY KEY,
    username       VARCHAR(20)  NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    CONSTRAINT uq_app_user_username UNIQUE (username)
);

-- the parent: a tournament managed by an admin.
-- the CHECKs repeat the request validation as a last line of defence
CREATE TABLE event (
    id          BIGINT       AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    game        VARCHAR(50)  NOT NULL,
    spots_left  INT          NOT NULL,
    team_a      VARCHAR(50)  NULL,
    team_b      VARCHAR(50)  NULL,
    start_time  DATETIME     NOT NULL,
    end_time    DATETIME     NOT NULL,
    CONSTRAINT chk_event_spots CHECK (spots_left >= 0),                    -- rule A can never be bypassed
    CONSTRAINT chk_event_times CHECK (start_time < end_time),
    CONSTRAINT chk_event_teams CHECK ((team_a IS NULL AND team_b IS NULL)  -- no teams, or two different ones
                                   OR (team_a IS NOT NULL AND team_b IS NOT NULL AND team_a <> team_b))
);

-- the child: one player's place in one event (the API calls it an "entry": /api/entry).
-- Both foreign keys have no ON DELETE CASCADE: an event with sign-ups cannot be deleted
-- (P5 answers 409), and neither can an account with sign-ups
CREATE TABLE signup (
    id           BIGINT       AUTO_INCREMENT PRIMARY KEY,
    event_id     BIGINT       NOT NULL,
    owner_id     BIGINT       NOT NULL,
    created_at   DATETIME     NOT NULL,
    association  VARCHAR(50)  NULL,
    CONSTRAINT fk_signup_event FOREIGN KEY (event_id) REFERENCES event (id),
    CONSTRAINT fk_signup_owner FOREIGN KEY (owner_id) REFERENCES app_user (id),
    -- one entry per player per event; SignupService.create checks it first, with a clear message
    CONSTRAINT uq_signup_event_owner UNIQUE (event_id, owner_id)
);

-- ---------- sample data ----------
-- Passwords follow the class pattern <name>1234 (admin1234, loop1234, back1234, 1271234), stored as BCrypt hashes.
-- The ids are fixed by the insert order, so api.http and the tests can rely on them.

-- accounts: id 1 admin (rule D), 2 loop and 3 back (own the sign-ups), 4 '127' (owns nothing: empty C3, never the owner)
INSERT INTO app_user (username, password_hash, role) VALUES ('admin', '$2a$10$8GIuHc2cp55HDtQXKnmAIeCe96sDjVCRtFkrfR2LbwFzvt5k507ze', 'ADMIN');
INSERT INTO app_user (username, password_hash, role) VALUES ('loop',  '$2a$10$XLgtxxy9W0lgZx40pvKFp.gf4TFa58iAUoHBMGVsYb5rBkmw3pYmu', 'USER');
INSERT INTO app_user (username, password_hash, role) VALUES ('back',  '$2a$10$AYmZtACrDyuks4F3No5KMe5ZO0uXEAHroRuGX710uY3Q.9keraPAC', 'USER');
INSERT INTO app_user (username, password_hash, role) VALUES ('127',   '$2a$10$X2Qhyj3H0CLtKvPgUKb4q.y9GB0mVrlcrSxKWT4Srg87HyshtYxWK', 'USER');

-- events. spots_left is what is still free AFTER the sign-ups below, so the numbers agree:
--   1 Winter Cup:  team event, 10 places, 2 taken -> 8 left.  Rule B: association must be 'navi' or 'vitality'
--   2 Duel Night:  maxPlayers = 2, both taken     -> 0 left.  Rule A: the next sign-up gets 409
--   3 Aim Arena:   no teams, 32 places, 2 taken   -> 30 left. Rule B: association must be empty
-- events 1 and 3 are both CS1.6, so P2's ?game=cs1.6 returns two of the three
INSERT INTO event (name, game, spots_left, team_a, team_b, start_time, end_time)
    VALUES ('Winter Cup', 'CS1.6',    8,  'navi', 'vitality', '2026-12-20 10:00:00', '2026-12-20 18:00:00');
INSERT INTO event (name, game, spots_left, team_a, team_b, start_time, end_time)
    VALUES ('Duel Night', 'Tekken 8', 0,  NULL,   NULL,       '2026-12-18 19:00:00', '2026-12-18 22:00:00');
INSERT INTO event (name, game, spots_left, team_a, team_b, start_time, end_time)
    VALUES ('Aim Arena',  'CS1.6',    30, NULL,   NULL,       '2027-01-09 12:00:00', '2027-01-09 16:00:00');

-- sign-ups (the API's "entries"): 6, loop owns 1-3 and back owns 4-6, two in each event.
-- Rule C: back changing sign-up 1 (loop's) gets 403.  P5: deleting event 1 gets 409, it still has sign-ups
INSERT INTO signup (event_id, owner_id, created_at, association) VALUES (1, 2, '2026-12-01 09:00:00', 'navi');
INSERT INTO signup (event_id, owner_id, created_at, association) VALUES (2, 2, '2026-12-01 09:05:00', NULL);
INSERT INTO signup (event_id, owner_id, created_at, association) VALUES (3, 2, '2026-12-02 18:30:00', NULL);
INSERT INTO signup (event_id, owner_id, created_at, association) VALUES (1, 3, '2026-12-03 12:00:00', 'vitality');
INSERT INTO signup (event_id, owner_id, created_at, association) VALUES (2, 3, '2026-12-03 12:10:00', NULL);
INSERT INTO signup (event_id, owner_id, created_at, association) VALUES (3, 3, '2026-12-04 20:45:00', NULL);

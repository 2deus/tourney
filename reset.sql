-- Back to the starting state. Run inside tourneydb (USE tourneydb;).
-- The tests run this same file on an in-memory H2 database (application-test.properties),
-- so every statement here must work on both MySQL and H2.

-- children before parents: a table can only be dropped once nothing points at it
DROP TABLE IF EXISTS appointment;   -- left over from the room example; removed from this file in B3
DROP TABLE IF EXISTS demo;          -- left over from the room example; removed from this file in B3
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
    CONSTRAINT fk_signup_owner FOREIGN KEY (owner_id) REFERENCES app_user (id)
);

-- Three accounts (id 1, 2, 3). Passwords (for class only): mina1234, omar1234, admin1234.
-- B3 replaces them with the proposal's admin, loop, back and 127, and adds the events and entries.
INSERT INTO app_user (username, password_hash, role) VALUES ('mina',  '$2a$10$ix/.xals1cT5fBy84xYGd./rBgU.YjsOFZ0hS649iIxeUqTiiOLzK', 'USER');
INSERT INTO app_user (username, password_hash, role) VALUES ('omar',  '$2a$10$50tuC8ry/VwJ7KOPT6EDb.1ncKve70rMAeSz9td9eL0Ow6UGeVUX6', 'USER');
INSERT INTO app_user (username, password_hash, role) VALUES ('admin', '$2a$10$8GIuHc2cp55HDtQXKnmAIeCe96sDjVCRtFkrfR2LbwFzvt5k507ze', 'ADMIN');

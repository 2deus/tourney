-- One-time setup, run as root: the database and the user the app connects as.
-- Then put the user's password into .env (DB_PASSWORD) and run reset.sql for the tables and sample data.
--   mysql shell (logged in as root):  source /path/to/root/of/project/setup.sql;
-- IF NOT EXISTS: running it again is harmless (an existing user keeps its password).
-- The password is the sample one for running the project locally in class, not a real secret.

CREATE DATABASE IF NOT EXISTS tourneydb;

CREATE USER IF NOT EXISTS 'tourneyapp'@'localhost' IDENTIFIED BY 'tourneyapp1234';

-- everything on this one database, nothing elsewhere
GRANT ALL PRIVILEGES ON tourneydb.* TO 'tourneyapp'@'localhost';
FLUSH PRIVILEGES;

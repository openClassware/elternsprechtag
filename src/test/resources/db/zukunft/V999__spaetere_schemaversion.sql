-- Only for DatabaseAfterRollbackTest: a schema version that is newer than everything under
-- db/migration. It deliberately does NOT stand in db/migration but in a directory that exclusively
-- this test takes into its Flyway search paths.
--
-- What it creates does not matter — needed is solely the entry in the history table that a
-- subsequent run without this directory finds as "future".
CREATE TABLE spaetere_schemaversion (id uuid PRIMARY KEY);

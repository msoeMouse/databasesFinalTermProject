-- Replace the placeholder before running this script.
CREATE USER IF NOT EXISTS 'cafeteria_app'@'localhost'
    IDENTIFIED BY 'CAFETERIA_PLACEHOLDER';
GRANT SELECT, INSERT, UPDATE, DELETE
    ON cafeteriareviewdb.* TO 'cafeteria_app'@'localhost';

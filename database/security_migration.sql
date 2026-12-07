-- Run once against an existing database before starting the updated application.
ALTER TABLE Account MODIFY password VARCHAR(255) NOT NULL;

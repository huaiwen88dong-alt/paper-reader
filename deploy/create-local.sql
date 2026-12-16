-- MySQL 8.4, local development only. Run once as an administrator.
-- Stop on errors. Save the generated password privately.
CREATE DATABASE paper_reader CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'paper_dev'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
    ON paper_reader.* TO 'paper_dev'@'localhost';

-- The office's first rooms. Flyway runs this once, so a removed room doesn't come back.
INSERT INTO room (name, size) VALUES ('Neem', 4), ('Tulsi', 8), ('Banyan', 20);

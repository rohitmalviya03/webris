-- Seed data runs on every startup; INSERT IGNORE skips duplicates safely

-- Default center
INSERT IGNORE INTO centers (id, name, address, phone, email, is_active)
VALUES (1, 'ABC Diagnostic Center', '123 Medical Street, City', '+91-9876543210', 'contact@abcdiag.com', 1);

-- Users are created by DataInitializer from the SEED_*_PASSWORD env vars

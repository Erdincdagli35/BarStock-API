CREATE TABLE IF NOT EXISTS application_info (
    id BIGSERIAL PRIMARY KEY,
    app_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
INSERT INTO application_info (app_name)
SELECT 'BufeStock'
WHERE NOT EXISTS (SELECT 1 FROM application_info WHERE app_name = 'BufeStock');
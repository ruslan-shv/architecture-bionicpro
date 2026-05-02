CREATE TABLE IF NOT EXISTS clients (
    id SERIAL PRIMARY KEY,
    keycloak_id VARCHAR(255) UNIQUE NOT NULL,
    username VARCHAR(100) NOT NULL,
    email VARCHAR(255),
    first_name VARCHAR(100),
    last_name VARCHAR(100),
    prosthesis_model VARCHAR(100),
    region VARCHAR(100),
    created_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS telemetry (
    id SERIAL PRIMARY KEY,
    client_id INTEGER REFERENCES clients(id),
    ts TIMESTAMP NOT NULL,
    steps_count INTEGER DEFAULT 0,
    battery_level FLOAT DEFAULT 100.0,
    signal_strength FLOAT DEFAULT 0.0,
    error_code INTEGER DEFAULT 0,
    wear_hours FLOAT DEFAULT 0.0
);

INSERT INTO clients (keycloak_id, username, email, first_name, last_name, prosthesis_model, region)
VALUES
    ('prothetic1-uuid', 'prothetic1', 'prothetic1@example.com', 'Prothetic', 'One', 'BioPro-X100', 'Moscow'),
    ('prothetic2-uuid', 'prothetic2', 'prothetic2@example.com', 'Prothetic', 'Two', 'BioPro-X200', 'SPb'),
    ('prothetic3-uuid', 'prothetic3', 'prothetic3@example.com', 'Prothetic', 'Three', 'BioPro-X100', 'Kazan')
ON CONFLICT (keycloak_id) DO NOTHING;

INSERT INTO telemetry (client_id, ts, steps_count, battery_level, signal_strength, error_code, wear_hours)
SELECT
    c.id,
    gs,
    (random() * 5000 + 1000)::int,
    round((random() * 40 + 60)::numeric, 1),
    round((random() * 100)::numeric, 1),
    CASE WHEN random() < 0.05 THEN (random() * 10 + 1)::int ELSE 0 END,
    round((random() * 8 + 2)::numeric, 1)
FROM clients c
CROSS JOIN generate_series(
    NOW() - interval '30 days',
    NOW(),
    interval '1 hour'
) gs;

ALTER TABLE clients REPLICA IDENTITY FULL;
ALTER TABLE telemetry REPLICA IDENTITY FULL;

CREATE PUBLICATION crm_publication FOR TABLE clients, telemetry;

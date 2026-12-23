-- V2: Customer Profiles, Vehicles, and Connector Master Data

CREATE TABLE connector_types (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    current_type VARCHAR(5) NOT NULL CHECK (current_type IN ('AC', 'DC')),
    standard_spec VARCHAR(100),
    max_rated_power_kw NUMERIC(8,2) NOT NULL,
    description TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE driver_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    driving_license_ref VARCHAR(100),
    emergency_contact_name VARCHAR(120),
    emergency_contact_mobile VARCHAR(20),
    total_sessions INT NOT NULL DEFAULT 0,
    total_energy_wh BIGINT NOT NULL DEFAULT 0,
    total_spent_paise BIGINT NOT NULL DEFAULT 0,
    co2_saved_grams BIGINT NOT NULL DEFAULT 0,
    wallet_balance_paise BIGINT NOT NULL DEFAULT 0 CHECK (wallet_balance_paise >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE vehicle_manufacturers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL UNIQUE,
    country VARCHAR(80) NOT NULL DEFAULT 'India',
    logo_url TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE vehicle_models (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    manufacturer_id UUID NOT NULL REFERENCES vehicle_manufacturers(id) ON DELETE RESTRICT,
    name VARCHAR(120) NOT NULL,
    category VARCHAR(30) NOT NULL CHECK (category IN ('TWO_WHEELER', 'THREE_WHEELER', 'CAR', 'COMMERCIAL', 'BUS')),
    battery_capacity_wh BIGINT NOT NULL CHECK (battery_capacity_wh > 0),
    max_ac_power_w INT NOT NULL CHECK (max_ac_power_w >= 0),
    max_dc_power_w INT NOT NULL DEFAULT 0 CHECK (max_dc_power_w >= 0),
    range_km INT,
    compatible_connector_codes TEXT[] NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (manufacturer_id, name)
);

CREATE TABLE vehicles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    model_id UUID REFERENCES vehicle_models(id) ON DELETE SET NULL,
    manufacturer_name VARCHAR(100) NOT NULL,
    model_name VARCHAR(120) NOT NULL,
    category VARCHAR(30) NOT NULL CHECK (category IN ('TWO_WHEELER', 'THREE_WHEELER', 'CAR', 'COMMERCIAL', 'BUS')),
    registration_number VARCHAR(30) NOT NULL UNIQUE,
    battery_capacity_wh BIGINT NOT NULL CHECK (battery_capacity_wh > 0),
    max_ac_power_w INT NOT NULL CHECK (max_ac_power_w >= 0),
    max_dc_power_w INT NOT NULL DEFAULT 0 CHECK (max_dc_power_w >= 0),
    nickname VARCHAR(80),
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vehicles_user ON vehicles(user_id);

CREATE TABLE vehicle_connectors (
    vehicle_id UUID NOT NULL REFERENCES vehicles(id) ON DELETE CASCADE,
    connector_type_id UUID NOT NULL REFERENCES connector_types(id) ON DELETE RESTRICT,
    PRIMARY KEY (vehicle_id, connector_type_id)
);

-- Note: favourite_stations FK to charging_stations is added in V4 after charging_stations exists
CREATE TABLE favourite_stations (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    station_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, station_id)
);

-- V4: Charging Stations, Devices, Ports, Tariffs, Telemetry, and Events

CREATE TABLE charging_stations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_code VARCHAR(40) NOT NULL UNIQUE,
    host_profile_id UUID NOT NULL REFERENCES host_profiles(id) ON DELETE RESTRICT,
    property_id UUID REFERENCES host_properties(id) ON DELETE SET NULL,
    name VARCHAR(200) NOT NULL,
    slug VARCHAR(220) NOT NULL UNIQUE,
    description TEXT,
    station_type VARCHAR(40) NOT NULL CHECK (station_type IN (
        'RESIDENTIAL', 'SOCIETY', 'HIGHWAY_DHABA', 'HIGHWAY_RESTAURANT', 'RURAL_KIRANA',
        'TEA_STALL', 'FARM', 'HOTEL', 'OFFICE', 'COMMERCIAL', 'SHOPPING_CENTRE', 'PUBLIC_HUB'
    )),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_APPROVAL'
        CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'ACTIVE', 'MAINTENANCE', 'SUSPENDED', 'OFFLINE')),
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    is_private_residential BOOLEAN NOT NULL DEFAULT FALSE,
    is_open_24x7 BOOLEAN NOT NULL DEFAULT FALSE,
    has_solar BOOLEAN NOT NULL DEFAULT FALSE,
    address_line VARCHAR(300) NOT NULL,
    area VARCHAR(120) NOT NULL,
    city VARCHAR(100) NOT NULL,
    taluka VARCHAR(100),
    district VARCHAR(100) NOT NULL DEFAULT 'Pune',
    state VARCHAR(100) NOT NULL DEFAULT 'Maharashtra',
    pin_code VARCHAR(10) NOT NULL,
    location geometry(Point, 4326) NOT NULL,
    approximate_location geometry(Point, 4326) NOT NULL,
    corridor_tag VARCHAR(80),
    opening_time TIME,
    closing_time TIME,
    cancellation_policy TEXT NOT NULL DEFAULT 'Free cancellation up to 30 minutes before slot start time.',
    contact_display_name VARCHAR(120),
    contact_phone_masked VARCHAR(20),
    supported_categories TEXT[] NOT NULL DEFAULT ARRAY['CAR','TWO_WHEELER'],
    average_rating NUMERIC(3,2) NOT NULL DEFAULT 0.00,
    total_reviews INT NOT NULL DEFAULT 0,
    parking_fee_paise BIGINT NOT NULL DEFAULT 0 CHECK (parking_fee_paise >= 0),
    service_fee_paise BIGINT NOT NULL DEFAULT 0 CHECK (service_fee_paise >= 0),
    base_tariff_paise_per_kwh BIGINT NOT NULL CHECK (base_tariff_paise_per_kwh > 0),
    primary_image_url TEXT,
    version BIGINT NOT NULL DEFAULT 0,
    published_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_stations_location_gist ON charging_stations USING GIST (location);
CREATE INDEX idx_stations_approx_gist ON charging_stations USING GIST (approximate_location);
CREATE INDEX idx_stations_status ON charging_stations(status);
CREATE INDEX idx_stations_city_area ON charging_stations(city, area);
CREATE INDEX idx_stations_host ON charging_stations(host_profile_id);

-- Wire FK on favourite_stations now that charging_stations exists
ALTER TABLE favourite_stations
    ADD CONSTRAINT fk_favourite_stations_station
    FOREIGN KEY (station_id) REFERENCES charging_stations(id) ON DELETE CASCADE;

ALTER TABLE host_applications
    ADD CONSTRAINT fk_host_applications_station
    FOREIGN KEY (approved_station_id) REFERENCES charging_stations(id) ON DELETE SET NULL;

CREATE TABLE station_amenities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    amenity_code VARCHAR(40) NOT NULL CHECK (amenity_code IN (
        'PARKING', 'WASHROOM', 'RESTAURANT', 'WIFI', 'SOLAR_CHARGING', 'WAITING_LOUNGE',
        'TEA_STALL', 'CCTV', 'SECURITY', 'COVERED_PARKING', 'DRINKING_WATER', 'SHOPPING', 'AIR_FILL'
    )),
    label VARCHAR(80) NOT NULL,
    UNIQUE (station_id, amenity_code)
);

CREATE TABLE station_images (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    image_url TEXT NOT NULL,
    storage_key VARCHAR(500),
    caption VARCHAR(200),
    sort_order INT NOT NULL DEFAULT 0,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE station_availability (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    is_open BOOLEAN NOT NULL DEFAULT TRUE,
    open_time TIME NOT NULL DEFAULT '00:00',
    close_time TIME NOT NULL DEFAULT '23:59',
    UNIQUE (station_id, day_of_week)
);

CREATE TABLE charging_devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_code VARCHAR(64) NOT NULL UNIQUE,
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    manufacturer VARCHAR(120) NOT NULL,
    model VARCHAR(120) NOT NULL,
    serial_number VARCHAR(120) NOT NULL UNIQUE,
    protocol VARCHAR(40) NOT NULL DEFAULT 'SIMULATED_MQTT'
        CHECK (protocol IN ('SIMULATED_MQTT', 'ESP32_MQTT', 'OCPP_1_6J_ADAPTER', 'OCPP_2_0_1_ADAPTER')),
    firmware_version VARCHAR(40) DEFAULT '1.0.0-sim',
    rated_power_w INT NOT NULL CHECK (rated_power_w > 0),
    online_status VARCHAR(25) NOT NULL DEFAULT 'ONLINE'
        CHECK (online_status IN ('ONLINE', 'OFFLINE', 'FAULTED', 'MAINTENANCE', 'RECONNECTING')),
    is_simulated BOOLEAN NOT NULL DEFAULT TRUE,
    last_heartbeat_at TIMESTAMPTZ,
    last_meter_wh BIGINT NOT NULL DEFAULT 0 CHECK (last_meter_wh >= 0),
    temperature_c NUMERIC(5,2),
    last_ip VARCHAR(64),
    secret_hash VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_charging_devices_station ON charging_devices(station_id);
CREATE INDEX idx_charging_devices_status ON charging_devices(online_status);

CREATE TABLE charging_ports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    device_id UUID NOT NULL REFERENCES charging_devices(id) ON DELETE CASCADE,
    connector_type_id UUID NOT NULL REFERENCES connector_types(id) ON DELETE RESTRICT,
    port_number SMALLINT NOT NULL,
    port_label VARCHAR(40) NOT NULL,
    current_type VARCHAR(5) NOT NULL CHECK (current_type IN ('AC', 'DC')),
    max_power_w INT NOT NULL CHECK (max_power_w > 0),
    status VARCHAR(25) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (status IN ('AVAILABLE', 'OCCUPIED', 'RESERVED', 'OFFLINE', 'FAULT', 'MAINTENANCE')),
    tariff_override_paise_per_kwh BIGINT CHECK (tariff_override_paise_per_kwh IS NULL OR tariff_override_paise_per_kwh > 0),
    last_status_change_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (device_id, port_number)
);

CREATE INDEX idx_charging_ports_station ON charging_ports(station_id);
CREATE INDEX idx_charging_ports_status ON charging_ports(status);

CREATE TABLE station_tariffs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    port_id UUID REFERENCES charging_ports(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL DEFAULT 'Standard Tariff',
    price_paise_per_kwh BIGINT NOT NULL CHECK (price_paise_per_kwh > 0),
    parking_fee_paise BIGINT NOT NULL DEFAULT 0,
    service_fee_paise BIGINT NOT NULL DEFAULT 0,
    peak_start_time TIME,
    peak_end_time TIME,
    peak_multiplier NUMERIC(4,2) NOT NULL DEFAULT 1.00,
    effective_from TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    effective_to TIMESTAMPTZ,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE tariff_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    old_price_paise_per_kwh BIGINT,
    new_price_paise_per_kwh BIGINT NOT NULL,
    changed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reason TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE device_heartbeats (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_id UUID NOT NULL REFERENCES charging_devices(id) ON DELETE CASCADE,
    status VARCHAR(25) NOT NULL,
    rssi_dbm INT,
    temperature_c NUMERIC(5,2),
    uptime_seconds BIGINT,
    firmware_version VARCHAR(40),
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_device_heartbeats_device_time ON device_heartbeats(device_id, received_at DESC);

CREATE TABLE device_telemetry (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id VARCHAR(100) NOT NULL UNIQUE,
    device_id UUID NOT NULL REFERENCES charging_devices(id) ON DELETE CASCADE,
    session_id UUID,
    port_number SMALLINT,
    meter_wh BIGINT NOT NULL CHECK (meter_wh >= 0),
    power_w INT NOT NULL CHECK (power_w >= 0),
    voltage_v NUMERIC(6,2),
    current_a NUMERIC(6,2),
    temperature_c NUMERIC(5,2),
    soc_percent NUMERIC(5,2),
    is_offline_buffered BOOLEAN NOT NULL DEFAULT FALSE,
    recorded_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_device_telemetry_device_time ON device_telemetry(device_id, recorded_at DESC);
CREATE INDEX idx_device_telemetry_session ON device_telemetry(session_id, recorded_at ASC);

CREATE TABLE device_commands (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    command_id VARCHAR(100) NOT NULL UNIQUE,
    device_id UUID NOT NULL REFERENCES charging_devices(id) ON DELETE CASCADE,
    session_id UUID,
    command_type VARCHAR(40) NOT NULL CHECK (command_type IN (
        'START_CHARGING', 'STOP_CHARGING', 'REBOOT', 'GET_STATUS', 'SET_LIMIT', 'SIMULATE_FAULT'
    )),
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(25) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SENT', 'ACKNOWLEDGED', 'FAILED', 'TIMEOUT')),
    ack_payload JSONB,
    sent_at TIMESTAMPTZ,
    acknowledged_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE device_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id VARCHAR(100) NOT NULL UNIQUE,
    device_id UUID NOT NULL REFERENCES charging_devices(id) ON DELETE CASCADE,
    event_type VARCHAR(60) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO' CHECK (severity IN ('INFO', 'WARN', 'ERROR', 'CRITICAL')),
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    occurred_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_device_events_device_time ON device_events(device_id, occurred_at DESC);

CREATE TABLE device_faults (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_id UUID NOT NULL REFERENCES charging_devices(id) ON DELETE CASCADE,
    fault_code VARCHAR(60) NOT NULL,
    description TEXT NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'HIGH' CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    status VARCHAR(25) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'RESOLVED')),
    detected_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ,
    resolved_by UUID REFERENCES users(id) ON DELETE SET NULL,
    resolution_notes TEXT
);

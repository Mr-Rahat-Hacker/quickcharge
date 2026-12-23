-- V5: Bookings, Charging Sessions, Meter Readings, and Offline Sync

CREATE TABLE bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_reference VARCHAR(32) NOT NULL UNIQUE,
    idempotency_key VARCHAR(100) UNIQUE,
    driver_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE RESTRICT,
    port_id UUID NOT NULL REFERENCES charging_ports(id) ON DELETE RESTRICT,
    vehicle_id UUID REFERENCES vehicles(id) ON DELETE SET NULL,
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'CONFIRMED' CHECK (status IN (
        'PENDING', 'CONFIRMED', 'CHECKED_IN', 'ACTIVE', 'COMPLETED', 'CANCELLED', 'EXPIRED', 'NO_SHOW'
    )),
    -- Locked pricing snapshot captured at booking time
    agreed_tariff_paise_per_kwh BIGINT NOT NULL CHECK (agreed_tariff_paise_per_kwh > 0),
    agreed_parking_fee_paise BIGINT NOT NULL DEFAULT 0,
    agreed_service_fee_paise BIGINT NOT NULL DEFAULT 0,
    agreed_commission_bps INT NOT NULL CHECK (agreed_commission_bps BETWEEN 0 AND 10000),
    estimated_energy_wh BIGINT NOT NULL DEFAULT 0,
    estimated_amount_paise BIGINT NOT NULL DEFAULT 0,
    qr_code_token VARCHAR(120) NOT NULL UNIQUE,
    checked_in_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    cancellation_reason TEXT,
    rescheduled_from_booking_id UUID REFERENCES bookings(id) ON DELETE SET NULL,
    expires_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_booking_time_range CHECK (end_time > start_time)
);

-- Database-level overlap prevention for active/confirmed bookings on the same charging port
ALTER TABLE bookings
    ADD CONSTRAINT excl_booking_no_overlap
    EXCLUDE USING gist (
        port_id WITH =,
        tstzrange(start_time, end_time) WITH &&
    )
    WHERE (status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN', 'ACTIVE'));

CREATE INDEX idx_bookings_driver ON bookings(driver_user_id, created_at DESC);
CREATE INDEX idx_bookings_station ON bookings(station_id, start_time DESC);
CREATE INDEX idx_bookings_status ON bookings(status);

CREATE TABLE booking_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    from_status VARCHAR(25),
    to_status VARCHAR(25) NOT NULL,
    changed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE charging_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_reference VARCHAR(40) NOT NULL UNIQUE,
    booking_id UUID REFERENCES bookings(id) ON DELETE SET NULL,
    driver_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    host_profile_id UUID NOT NULL REFERENCES host_profiles(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE RESTRICT,
    port_id UUID NOT NULL REFERENCES charging_ports(id) ON DELETE RESTRICT,
    device_id UUID NOT NULL REFERENCES charging_devices(id) ON DELETE RESTRICT,
    vehicle_id UUID REFERENCES vehicles(id) ON DELETE SET NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'CREATED' CHECK (status IN (
        'CREATED', 'AUTHORIZED', 'STARTING', 'CHARGING', 'STOPPING',
        'STOPPED', 'SYNC_PENDING', 'COMPLETED', 'FAULTED', 'UNDER_REVIEW'
    )),
    authorized_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    initial_meter_wh BIGINT NOT NULL DEFAULT 0 CHECK (initial_meter_wh >= 0),
    current_meter_wh BIGINT NOT NULL DEFAULT 0 CHECK (current_meter_wh >= 0),
    final_meter_wh BIGINT CHECK (final_meter_wh IS NULL OR final_meter_wh >= 0),
    energy_consumed_wh BIGINT NOT NULL DEFAULT 0 CHECK (energy_consumed_wh >= 0),
    estimated_soc_start NUMERIC(5,2) DEFAULT 25.00,
    estimated_soc_current NUMERIC(5,2) DEFAULT 25.00,
    is_soc_simulated BOOLEAN NOT NULL DEFAULT TRUE,
    current_power_w INT NOT NULL DEFAULT 0,
    current_voltage_v NUMERIC(6,2) DEFAULT 230.00,
    current_ampere_a NUMERIC(6,2) DEFAULT 0.00,
    device_temperature_c NUMERIC(5,2) DEFAULT 32.00,
    network_status VARCHAR(20) NOT NULL DEFAULT 'ONLINE' CHECK (network_status IN ('ONLINE', 'OFFLINE', 'SYNCING')),
    -- Locked financial terms
    agreed_tariff_paise_per_kwh BIGINT NOT NULL CHECK (agreed_tariff_paise_per_kwh > 0),
    agreed_parking_fee_paise BIGINT NOT NULL DEFAULT 0,
    agreed_service_fee_paise BIGINT NOT NULL DEFAULT 0,
    agreed_commission_bps INT NOT NULL CHECK (agreed_commission_bps BETWEEN 0 AND 10000),
    energy_amount_paise BIGINT NOT NULL DEFAULT 0,
    gross_amount_paise BIGINT NOT NULL DEFAULT 0,
    platform_commission_paise BIGINT NOT NULL DEFAULT 0,
    host_settlement_paise BIGINT NOT NULL DEFAULT 0,
    stop_reason VARCHAR(60),
    reconciled BOOLEAN NOT NULL DEFAULT FALSE,
    last_synced_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_charging_sessions_driver ON charging_sessions(driver_user_id, created_at DESC);
CREATE INDEX idx_charging_sessions_host ON charging_sessions(host_profile_id, created_at DESC);
CREATE INDEX idx_charging_sessions_station ON charging_sessions(station_id, created_at DESC);
CREATE INDEX idx_charging_sessions_status ON charging_sessions(status);

CREATE TABLE meter_readings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id VARCHAR(100) NOT NULL UNIQUE,
    session_id UUID NOT NULL REFERENCES charging_sessions(id) ON DELETE CASCADE,
    device_id UUID NOT NULL REFERENCES charging_devices(id) ON DELETE RESTRICT,
    sequence_number INT NOT NULL,
    meter_wh BIGINT NOT NULL CHECK (meter_wh >= 0),
    delta_wh BIGINT NOT NULL DEFAULT 0,
    power_w INT NOT NULL DEFAULT 0,
    voltage_v NUMERIC(6,2),
    current_a NUMERIC(6,2),
    temperature_c NUMERIC(5,2),
    estimated_soc_percent NUMERIC(5,2),
    source VARCHAR(30) NOT NULL DEFAULT 'SIMULATED_DEVICE'
        CHECK (source IN ('SIMULATED_DEVICE', 'MQTT_LIVE', 'OFFLINE_SYNC', 'ESP32', 'OCPP')),
    is_valid BOOLEAN NOT NULL DEFAULT TRUE,
    validation_note VARCHAR(200),
    recorded_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_meter_readings_session_seq ON meter_readings(session_id, sequence_number ASC);

CREATE TABLE charging_session_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id VARCHAR(100) NOT NULL UNIQUE,
    session_id UUID NOT NULL REFERENCES charging_sessions(id) ON DELETE CASCADE,
    event_type VARCHAR(50) NOT NULL,
    from_status VARCHAR(25),
    to_status VARCHAR(25),
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE offline_sync_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id VARCHAR(100) NOT NULL UNIQUE,
    device_id UUID REFERENCES charging_devices(id) ON DELETE SET NULL,
    session_id UUID REFERENCES charging_sessions(id) ON DELETE SET NULL,
    user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    event_type VARCHAR(50) NOT NULL,
    payload JSONB NOT NULL,
    sync_status VARCHAR(25) NOT NULL DEFAULT 'PENDING'
        CHECK (sync_status IN ('PENDING', 'PROCESSED', 'DUPLICATE', 'CONFLICT', 'REJECTED')),
    conflict_details TEXT,
    client_recorded_at TIMESTAMPTZ NOT NULL,
    server_processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_offline_sync_status ON offline_sync_events(sync_status, created_at);

-- V6: Financial Ledger, Payments, Invoices, Settlements, Support, Disputes, Audit, Anomalies

CREATE TABLE commission_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    station_type VARCHAR(40),
    commission_bps INT NOT NULL CHECK (commission_bps BETWEEN 0 AND 5000),
    gst_bps INT NOT NULL DEFAULT 1800,
    effective_from TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    effective_to TIMESTAMPTZ,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE payment_orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_reference VARCHAR(50) NOT NULL UNIQUE,
    provider VARCHAR(30) NOT NULL CHECK (provider IN ('MOCK', 'RAZORPAY_TEST', 'RAZORPAY_LIVE')),
    provider_order_id VARCHAR(120) UNIQUE,
    idempotency_key VARCHAR(100) UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    session_id UUID REFERENCES charging_sessions(id) ON DELETE RESTRICT,
    booking_id UUID REFERENCES bookings(id) ON DELETE SET NULL,
    amount_paise BIGINT NOT NULL CHECK (amount_paise >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(30) NOT NULL DEFAULT 'CREATED'
        CHECK (status IN ('CREATED', 'PENDING', 'PAID', 'FAILED', 'CANCELLED', 'REFUNDED')),
    payment_method VARCHAR(30) CHECK (payment_method IN ('UPI', 'DEBIT_CARD', 'CREDIT_CARD', 'NET_BANKING', 'WALLET')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_reference VARCHAR(50) NOT NULL UNIQUE,
    payment_order_id UUID NOT NULL REFERENCES payment_orders(id) ON DELETE RESTRICT,
    provider VARCHAR(30) NOT NULL,
    provider_payment_id VARCHAR(120) UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    session_id UUID REFERENCES charging_sessions(id) ON DELETE RESTRICT,
    booking_id UUID REFERENCES bookings(id) ON DELETE SET NULL,
    host_profile_id UUID REFERENCES host_profiles(id) ON DELETE RESTRICT,
    station_id UUID REFERENCES charging_stations(id) ON DELETE RESTRICT,
    method VARCHAR(30) NOT NULL CHECK (method IN ('UPI', 'DEBIT_CARD', 'CREDIT_CARD', 'NET_BANKING', 'WALLET')),
    gross_amount_paise BIGINT NOT NULL CHECK (gross_amount_paise >= 0),
    platform_commission_paise BIGINT NOT NULL CHECK (platform_commission_paise >= 0),
    host_settlement_paise BIGINT NOT NULL CHECK (host_settlement_paise >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(30) NOT NULL DEFAULT 'SUCCESS'
        CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUND_INITIATED', 'REFUNDED', 'PARTIALLY_REFUNDED')),
    failure_reason TEXT,
    paid_at TIMESTAMPTZ,
    reconciled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_user ON payments(user_id, created_at DESC);
CREATE INDEX idx_payments_host ON payments(host_profile_id, created_at DESC);
CREATE INDEX idx_payments_session ON payments(session_id);

CREATE TABLE payment_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_order_id UUID REFERENCES payment_orders(id) ON DELETE SET NULL,
    payment_id UUID REFERENCES payments(id) ON DELETE SET NULL,
    provider_event_id VARCHAR(120) UNIQUE,
    event_type VARCHAR(60) NOT NULL,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    signature_verified BOOLEAN NOT NULL DEFAULT FALSE,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE invoices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_number VARCHAR(40) NOT NULL UNIQUE,
    payment_id UUID UNIQUE REFERENCES payments(id) ON DELETE RESTRICT,
    session_id UUID UNIQUE REFERENCES charging_sessions(id) ON DELETE RESTRICT,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    host_profile_id UUID NOT NULL REFERENCES host_profiles(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE RESTRICT,
    energy_consumed_wh BIGINT NOT NULL DEFAULT 0,
    subtotal_paise BIGINT NOT NULL,
    parking_fee_paise BIGINT NOT NULL DEFAULT 0,
    service_fee_paise BIGINT NOT NULL DEFAULT 0,
    tax_paise BIGINT NOT NULL DEFAULT 0,
    total_paise BIGINT NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    pdf_storage_key VARCHAR(500),
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE invoice_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    description VARCHAR(255) NOT NULL,
    quantity NUMERIC(12,3) NOT NULL,
    unit VARCHAR(20) NOT NULL,
    unit_price_paise BIGINT NOT NULL,
    amount_paise BIGINT NOT NULL
);

-- Append-only financial ledger
CREATE TABLE financial_ledger (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    entry_number VARCHAR(50) NOT NULL UNIQUE,
    account_type VARCHAR(40) NOT NULL CHECK (account_type IN (
        'CUSTOMER_PAYMENT', 'PLATFORM_COMMISSION', 'HOST_PAYABLE', 'HOST_SETTLEMENT',
        'REFUND', 'PARKING_FEE', 'SERVICE_FEE', 'TAX_COLLECTED', 'ADJUSTMENT'
    )),
    direction VARCHAR(10) NOT NULL CHECK (direction IN ('CREDIT', 'DEBIT')),
    amount_paise BIGINT NOT NULL CHECK (amount_paise >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    reference_type VARCHAR(40) NOT NULL,
    reference_id UUID NOT NULL,
    host_profile_id UUID REFERENCES host_profiles(id) ON DELETE RESTRICT,
    description TEXT NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_financial_ledger_host ON financial_ledger(host_profile_id, recorded_at DESC);
CREATE INDEX idx_financial_ledger_ref ON financial_ledger(reference_type, reference_id);

CREATE TABLE host_earnings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_profile_id UUID NOT NULL REFERENCES host_profiles(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE RESTRICT,
    session_id UUID NOT NULL UNIQUE REFERENCES charging_sessions(id) ON DELETE RESTRICT,
    payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE RESTRICT,
    energy_consumed_wh BIGINT NOT NULL,
    gross_amount_paise BIGINT NOT NULL,
    commission_paise BIGINT NOT NULL,
    net_earning_paise BIGINT NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'PENDING_SETTLEMENT'
        CHECK (status IN ('PENDING_SETTLEMENT', 'INCLUDED_IN_SETTLEMENT', 'SETTLED', 'HELD_DISPUTE')),
    earned_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_host_earnings_host ON host_earnings(host_profile_id, status);

CREATE TABLE settlements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    settlement_number VARCHAR(40) NOT NULL UNIQUE,
    host_profile_id UUID NOT NULL REFERENCES host_profiles(id) ON DELETE RESTRICT,
    period_start TIMESTAMPTZ NOT NULL,
    period_end TIMESTAMPTZ NOT NULL,
    gross_amount_paise BIGINT NOT NULL,
    commission_paise BIGINT NOT NULL,
    net_payout_paise BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED'
        CHECK (status IN ('REQUESTED', 'PENDING_APPROVAL', 'APPROVED', 'PROCESSING', 'PAID', 'FAILED', 'REJECTED')),
    payout_reference VARCHAR(120),
    bank_reference_masked VARCHAR(60),
    approved_by UUID REFERENCES users(id) ON DELETE SET NULL,
    approved_at TIMESTAMPTZ,
    paid_at TIMESTAMPTZ,
    remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE settlement_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    settlement_id UUID NOT NULL REFERENCES settlements(id) ON DELETE CASCADE,
    host_earning_id UUID NOT NULL UNIQUE REFERENCES host_earnings(id) ON DELETE RESTRICT,
    amount_paise BIGINT NOT NULL
);

CREATE TABLE refunds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    refund_reference VARCHAR(40) NOT NULL UNIQUE,
    payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE RESTRICT,
    requested_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    approved_by UUID REFERENCES users(id) ON DELETE SET NULL,
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    reason TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED'
        CHECK (status IN ('REQUESTED', 'APPROVED', 'PROCESSED', 'REJECTED', 'FAILED')),
    provider_refund_id VARCHAR(120),
    processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Reviews, Support, Disputes, Notifications
CREATE TABLE reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    session_id UUID UNIQUE REFERENCES charging_sessions(id) ON DELETE SET NULL,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    title VARCHAR(150),
    comment TEXT,
    is_verified_session BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED' CHECK (status IN ('PUBLISHED', 'HIDDEN', 'FLAGGED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE review_responses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_id UUID NOT NULL UNIQUE REFERENCES reviews(id) ON DELETE CASCADE,
    host_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    response_text TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE support_tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_number VARCHAR(40) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    station_id UUID REFERENCES charging_stations(id) ON DELETE SET NULL,
    session_id UUID REFERENCES charging_sessions(id) ON DELETE SET NULL,
    assigned_to UUID REFERENCES users(id) ON DELETE SET NULL,
    category VARCHAR(50) NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    subject VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'WAITING_USER', 'RESOLVED', 'CLOSED')),
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE ticket_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES support_tickets(id) ON DELETE CASCADE,
    sender_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    message TEXT NOT NULL,
    is_internal BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE disputes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dispute_number VARCHAR(40) NOT NULL UNIQUE,
    raised_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    station_id UUID REFERENCES charging_stations(id) ON DELETE SET NULL,
    session_id UUID REFERENCES charging_sessions(id) ON DELETE SET NULL,
    payment_id UUID REFERENCES payments(id) ON DELETE SET NULL,
    dispute_type VARCHAR(50) NOT NULL CHECK (dispute_type IN (
        'BILLING_DISCREPANCY', 'METER_READING', 'CHARGER_FAILURE', 'NO_ACCESS', 'REFUND_DISPUTE', 'OTHER'
    )),
    amount_disputed_paise BIGINT DEFAULT 0,
    description TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'UNDER_REVIEW', 'RESOLVED_REFUND', 'RESOLVED_NO_ACTION', 'CLOSED')),
    resolution_notes TEXT,
    resolved_by UUID REFERENCES users(id) ON DELETE SET NULL,
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE dispute_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dispute_id UUID NOT NULL REFERENCES disputes(id) ON DELETE CASCADE,
    from_status VARCHAR(30),
    to_status VARCHAR(30) NOT NULL,
    changed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    message TEXT NOT NULL,
    type VARCHAR(40) NOT NULL,
    channel VARCHAR(20) NOT NULL DEFAULT 'IN_APP' CHECK (channel IN ('IN_APP', 'EMAIL', 'SMS', 'PUSH')),
    reference_type VARCHAR(40),
    reference_id UUID,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_user ON notifications(user_id, is_read, created_at DESC);

CREATE TABLE notification_preferences (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    sms_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    in_app_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    booking_alerts BOOLEAN NOT NULL DEFAULT TRUE,
    charging_alerts BOOLEAN NOT NULL DEFAULT TRUE,
    payment_alerts BOOLEAN NOT NULL DEFAULT TRUE,
    marketing_alerts BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Administration: Append-only audit logs, anomaly alerts, maintenance, settings
CREATE TABLE audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    actor_email VARCHAR(255),
    actor_role VARCHAR(80),
    action VARCHAR(100) NOT NULL,
    module VARCHAR(60) NOT NULL,
    entity_type VARCHAR(60),
    entity_id VARCHAR(100),
    summary TEXT NOT NULL,
    old_values JSONB,
    new_values JSONB,
    ip_address VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_module_time ON audit_logs(module, created_at DESC);
CREATE INDEX idx_audit_logs_actor ON audit_logs(actor_user_id, created_at DESC);

CREATE TABLE anomaly_alerts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    alert_code VARCHAR(50) NOT NULL UNIQUE,
    alert_type VARCHAR(60) NOT NULL CHECK (alert_type IN (
        'METER_RESET', 'DUPLICATE_EVENT', 'ABNORMAL_CONSUMPTION', 'DURATION_MISMATCH',
        'PAYMENT_MISMATCH', 'OFFLINE_SYNC_CONFLICT', 'RAPID_RECONNECT'
    )),
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    status VARCHAR(25) NOT NULL DEFAULT 'OPEN_REVIEW'
        CHECK (status IN ('OPEN_REVIEW', 'INVESTIGATING', 'DISMISSED_FALSE_POSITIVE', 'CONFIRMED_ISSUE', 'RESOLVED')),
    station_id UUID REFERENCES charging_stations(id) ON DELETE SET NULL,
    device_id UUID REFERENCES charging_devices(id) ON DELETE SET NULL,
    session_id UUID REFERENCES charging_sessions(id) ON DELETE SET NULL,
    description TEXT NOT NULL,
    evidence JSONB NOT NULL DEFAULT '{}'::jsonb,
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    review_notes TEXT,
    detected_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ
);

CREATE TABLE maintenance_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_number VARCHAR(40) NOT NULL UNIQUE,
    station_id UUID NOT NULL REFERENCES charging_stations(id) ON DELETE CASCADE,
    device_id UUID REFERENCES charging_devices(id) ON DELETE SET NULL,
    requested_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    assigned_technician_id UUID REFERENCES users(id) ON DELETE SET NULL,
    maintenance_type VARCHAR(40) NOT NULL CHECK (maintenance_type IN ('PREVENTIVE', 'CORRECTIVE', 'FIRMWARE', 'INSPECTION', 'SAFETY')),
    priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    scheduled_start TIMESTAMPTZ,
    scheduled_end TIMESTAMPTZ,
    status VARCHAR(25) NOT NULL DEFAULT 'SCHEDULED'
        CHECK (status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    description TEXT NOT NULL,
    resolution_notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE system_settings (
    setting_key VARCHAR(100) PRIMARY KEY,
    setting_value TEXT NOT NULL,
    value_type VARCHAR(20) NOT NULL DEFAULT 'STRING',
    category VARCHAR(50) NOT NULL DEFAULT 'GENERAL',
    description TEXT,
    updated_by UUID REFERENCES users(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

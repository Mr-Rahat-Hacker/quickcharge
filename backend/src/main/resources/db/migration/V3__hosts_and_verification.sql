-- V3: Host Management, Onboarding Applications, Verification, and Installation

CREATE TABLE host_organizations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    legal_name VARCHAR(200) NOT NULL,
    trade_name VARCHAR(200),
    category VARCHAR(60) NOT NULL CHECK (category IN (
        'INDIVIDUAL', 'HIGHWAY_RESTAURANT', 'DHABA', 'TEA_STALL', 'KIRANA_STORE',
        'FARMER', 'HOTEL', 'RESIDENTIAL_SOCIETY', 'COMMERCIAL_BUILDING', 'OFFICE',
        'SHOPPING_CENTRE', 'RURAL_ENTREPRENEUR', 'EV_OPERATOR'
    )),
    gst_number VARCHAR(30),
    pan_masked VARCHAR(20),
    contact_email VARCHAR(255) NOT NULL,
    contact_mobile VARCHAR(20) NOT NULL,
    registered_address TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE host_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    organization_id UUID REFERENCES host_organizations(id) ON DELETE SET NULL,
    host_type VARCHAR(20) NOT NULL CHECK (host_type IN ('INDIVIDUAL', 'BUSINESS')),
    business_name VARCHAR(200),
    business_category VARCHAR(60) NOT NULL,
    verification_status VARCHAR(40) NOT NULL DEFAULT 'PENDING'
        CHECK (verification_status IN ('PENDING', 'VERIFIED', 'SUSPENDED', 'REJECTED')),
    total_earnings_paise BIGINT NOT NULL DEFAULT 0,
    pending_settlement_paise BIGINT NOT NULL DEFAULT 0,
    total_sessions_hosted INT NOT NULL DEFAULT 0,
    total_energy_delivered_wh BIGINT NOT NULL DEFAULT 0,
    average_rating NUMERIC(3,2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE host_properties (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_profile_id UUID NOT NULL REFERENCES host_profiles(id) ON DELETE CASCADE,
    property_name VARCHAR(200) NOT NULL,
    property_type VARCHAR(60) NOT NULL,
    ownership_status VARCHAR(40) NOT NULL CHECK (ownership_status IN ('OWNED', 'LEASED', 'SOCIETY_AUTHORIZED', 'PARTNERSHIP')),
    parking_spaces INT NOT NULL CHECK (parking_spaces > 0),
    supported_vehicle_categories TEXT[] NOT NULL,
    access_type VARCHAR(20) NOT NULL DEFAULT 'PUBLIC' CHECK (access_type IN ('PUBLIC', 'RESTRICTED')),
    is_residential_private BOOLEAN NOT NULL DEFAULT FALSE,
    address_line TEXT NOT NULL,
    state VARCHAR(100) NOT NULL DEFAULT 'Maharashtra',
    district VARCHAR(100) NOT NULL,
    taluka VARCHAR(100),
    village VARCHAR(100),
    city VARCHAR(100) NOT NULL,
    pin_code VARCHAR(10) NOT NULL,
    location geometry(Point, 4326) NOT NULL,
    electricity_provider VARCHAR(120),
    connection_category VARCHAR(60),
    sanctioned_load_kw NUMERIC(8,2),
    available_capacity_kw NUMERIC(8,2),
    has_solar BOOLEAN NOT NULL DEFAULT FALSE,
    photo_keys TEXT[] DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_host_properties_geom ON host_properties USING GIST (location);
CREATE INDEX idx_host_properties_host ON host_properties(host_profile_id);

CREATE TABLE host_bank_references (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_profile_id UUID NOT NULL REFERENCES host_profiles(id) ON DELETE CASCADE,
    account_holder_name VARCHAR(150) NOT NULL,
    bank_name VARCHAR(120),
    masked_account_number VARCHAR(40) NOT NULL,
    ifsc_code VARCHAR(20),
    upi_reference VARCHAR(120),
    settlement_cycle VARCHAR(20) NOT NULL DEFAULT 'WEEKLY' CHECK (settlement_cycle IN ('DAILY', 'WEEKLY', 'BIWEEKLY', 'MONTHLY')),
    is_primary BOOLEAN NOT NULL DEFAULT TRUE,
    verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE host_applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_number VARCHAR(40) NOT NULL UNIQUE,
    applicant_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    host_profile_id UUID REFERENCES host_profiles(id) ON DELETE SET NULL,
    onboarding_type VARCHAR(30) NOT NULL CHECK (onboarding_type IN ('EXISTING_EQUIPMENT', 'REQUEST_INSTALLATION')),
    status VARCHAR(45) NOT NULL DEFAULT 'DRAFT' CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'DOCUMENT_REVIEW', 'ADDITIONAL_INFORMATION_REQUIRED',
        'FIELD_VERIFICATION_PENDING', 'TECHNICAL_INSPECTION_PENDING',
        'INSTALLATION_PENDING', 'APPROVED', 'ACTIVE', 'REJECTED', 'SUSPENDED'
    )),
    applicant_name VARCHAR(150) NOT NULL,
    mobile_number VARCHAR(20) NOT NULL,
    email VARCHAR(255) NOT NULL,
    host_type VARCHAR(20) NOT NULL CHECK (host_type IN ('INDIVIDUAL', 'BUSINESS')),
    business_name VARCHAR(200),
    business_category VARCHAR(60) NOT NULL,
    property_details JSONB NOT NULL DEFAULT '{}'::jsonb,
    location_details JSONB NOT NULL DEFAULT '{}'::jsonb,
    electricity_details JSONB NOT NULL DEFAULT '{}'::jsonb,
    equipment_details JSONB NOT NULL DEFAULT '{}'::jsonb,
    business_config JSONB NOT NULL DEFAULT '{}'::jsonb,
    settlement_config JSONB NOT NULL DEFAULT '{}'::jsonb,
    declaration_accepted BOOLEAN NOT NULL DEFAULT FALSE,
    submitted_at TIMESTAMPTZ,
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    reviewer_notes TEXT,
    rejection_reason TEXT,
    approved_station_id UUID,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_host_applications_user ON host_applications(applicant_user_id);
CREATE INDEX idx_host_applications_status ON host_applications(status);

CREATE TABLE host_application_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL REFERENCES host_applications(id) ON DELETE CASCADE,
    from_status VARCHAR(45),
    to_status VARCHAR(45) NOT NULL,
    changed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_host_app_history_app ON host_application_history(application_id, created_at DESC);

CREATE TABLE host_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL REFERENCES host_applications(id) ON DELETE CASCADE,
    document_type VARCHAR(60) NOT NULL CHECK (document_type IN (
        'IDENTITY_PROOF', 'PROPERTY_OWNERSHIP', 'ELECTRICITY_BILL',
        'INSTALLATION_PHOTO', 'EQUIPMENT_CERTIFICATION', 'ELECTRICAL_INSPECTION', 'OTHER'
    )),
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL CHECK (file_size_bytes > 0),
    storage_bucket VARCHAR(100) NOT NULL,
    storage_key VARCHAR(500) NOT NULL UNIQUE,
    checksum_sha256 VARCHAR(64),
    verification_status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED', 'RESUBMIT_REQUIRED')),
    verified_by UUID REFERENCES users(id) ON DELETE SET NULL,
    verified_at TIMESTAMPTZ,
    remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE verification_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_number VARCHAR(40) NOT NULL UNIQUE,
    application_id UUID NOT NULL REFERENCES host_applications(id) ON DELETE CASCADE,
    request_type VARCHAR(40) NOT NULL CHECK (request_type IN ('DOCUMENT', 'FIELD_VERIFICATION', 'TECHNICAL_INSPECTION', 'REINSPECTION')),
    priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ASSIGNED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    scheduled_at TIMESTAMPTZ,
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE verification_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    verification_request_id UUID NOT NULL REFERENCES verification_requests(id) ON DELETE CASCADE,
    assignee_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    assigned_by UUID REFERENCES users(id) ON DELETE SET NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ASSIGNED',
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ
);

CREATE TABLE field_inspections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    verification_request_id UUID NOT NULL REFERENCES verification_requests(id) ON DELETE CASCADE,
    inspector_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    application_id UUID NOT NULL REFERENCES host_applications(id) ON DELETE CASCADE,
    gps_location geometry(Point, 4326),
    gps_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    parking_accessible BOOLEAN,
    equipment_serial_verified VARCHAR(120),
    earthing_checked BOOLEAN,
    mcb_rating_verified VARCHAR(40),
    electrical_safety_ok BOOLEAN,
    photo_keys TEXT[] DEFAULT '{}',
    recommendation VARCHAR(30) CHECK (recommendation IN ('APPROVE', 'REJECT', 'REINSPECTION_REQUIRED', 'INSTALLATION_REQUIRED')),
    remarks TEXT,
    inspected_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE inspection_checklists (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    field_inspection_id UUID NOT NULL REFERENCES field_inspections(id) ON DELETE CASCADE,
    item_code VARCHAR(50) NOT NULL,
    item_label VARCHAR(200) NOT NULL,
    passed BOOLEAN,
    measured_value VARCHAR(100),
    notes TEXT
);

CREATE TABLE inspection_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    field_inspection_id UUID NOT NULL UNIQUE REFERENCES field_inspections(id) ON DELETE CASCADE,
    report_number VARCHAR(40) NOT NULL UNIQUE,
    summary TEXT NOT NULL,
    recommendation VARCHAR(30) NOT NULL,
    pdf_storage_key VARCHAR(500),
    disclaimer TEXT NOT NULL DEFAULT 'Actual electrical commissioning remains subject to qualified licensed electrical inspector approval.',
    generated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE installation_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_number VARCHAR(40) NOT NULL UNIQUE,
    application_id UUID NOT NULL REFERENCES host_applications(id) ON DELETE CASCADE,
    assigned_technician_id UUID REFERENCES users(id) ON DELETE SET NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED', 'SITE_SURVEY', 'QUOTED', 'APPROVED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    recommended_charger_model VARCHAR(120),
    estimated_cost_paise BIGINT,
    scheduled_date DATE,
    completed_at TIMESTAMPTZ,
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE installation_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    installation_request_id UUID NOT NULL REFERENCES installation_requests(id) ON DELETE CASCADE,
    from_status VARCHAR(30),
    to_status VARCHAR(30) NOT NULL,
    changed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

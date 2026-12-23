-- V7: Reference Master Data (Safe for both Dev and Production)

-- Roles
INSERT INTO roles (code, name, description, system_role) VALUES
('SUPER_ADMIN', 'Super Administrator', 'Full platform control across all modules and settings', TRUE),
('ADMIN', 'Operations Administrator', 'Manages hosts, stations, users, approvals, and operations', TRUE),
('EV_DRIVER', 'EV Driver', 'Searches stations, manages vehicles, books and charges EVs', TRUE),
('CHARGING_HOST', 'Charging Host', 'Owns properties, manages chargers, pricing, and earnings', TRUE),
('FIELD_VERIFIER', 'Field Verifier', 'Performs on-site property, GPS, and safety verification', TRUE),
('TECHNICIAN', 'Installation Technician', 'Handles charger installation, maintenance, and hardware checks', TRUE),
('FINANCE_EXECUTIVE', 'Finance Executive', 'Manages payments, refunds, ledger, and host settlements', TRUE),
('SUPPORT_EXECUTIVE', 'Support Executive', 'Handles customer support tickets and transaction disputes', TRUE);

-- Permissions
INSERT INTO permissions (code, module, description) VALUES
('USER_READ', 'users', 'View users'),
('USER_MANAGE', 'users', 'Suspend, activate, and assign roles'),
('HOST_APPLY', 'hosts', 'Submit host onboarding application'),
('HOST_MANAGE', 'hosts', 'Manage own stations, pricing, and earnings'),
('APPLICATION_REVIEW', 'verification', 'Review and approve/reject host applications'),
('INSPECTION_EXECUTE', 'verification', 'Perform field verification and inspections'),
('INSTALLATION_EXECUTE', 'verification', 'Manage equipment installation tasks'),
('STATION_VIEW', 'stations', 'View public charging stations'),
('STATION_MANAGE', 'stations', 'Manage charging station status and metadata'),
('BOOKING_CREATE', 'booking', 'Create and manage own bookings'),
('CHARGING_EXECUTE', 'charging', 'Start and stop authorized charging sessions'),
('PAYMENT_VIEW_ALL', 'payments', 'View platform-wide payments and ledger'),
('SETTLEMENT_APPROVE', 'settlements', 'Approve and process host settlements'),
('REFUND_APPROVE', 'payments', 'Approve and process refunds'),
('SUPPORT_MANAGE', 'support', 'Respond to tickets and resolve disputes'),
('AUDIT_READ', 'audit', 'View append-only audit logs and anomalies'),
('SYSTEM_CONFIG', 'administration', 'Manage system settings and master data');

-- Assign permissions to roles
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p WHERE r.code = 'SUPER_ADMIN';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'USER_READ','USER_MANAGE','APPLICATION_REVIEW','STATION_VIEW','STATION_MANAGE',
    'PAYMENT_VIEW_ALL','SUPPORT_MANAGE','AUDIT_READ'
) WHERE r.code = 'ADMIN';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'STATION_VIEW','BOOKING_CREATE','CHARGING_EXECUTE','HOST_APPLY'
) WHERE r.code = 'EV_DRIVER';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'STATION_VIEW','HOST_APPLY','HOST_MANAGE','BOOKING_CREATE','CHARGING_EXECUTE'
) WHERE r.code = 'CHARGING_HOST';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'STATION_VIEW','INSPECTION_EXECUTE'
) WHERE r.code = 'FIELD_VERIFIER';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'STATION_VIEW','INSTALLATION_EXECUTE','INSPECTION_EXECUTE'
) WHERE r.code = 'TECHNICIAN';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'PAYMENT_VIEW_ALL','SETTLEMENT_APPROVE','REFUND_APPROVE','AUDIT_READ'
) WHERE r.code = 'FINANCE_EXECUTIVE';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code IN (
    'USER_READ','STATION_VIEW','SUPPORT_MANAGE'
) WHERE r.code = 'SUPPORT_EXECUTIVE';

-- Connector Types (Indian EV standards)
INSERT INTO connector_types (code, name, current_type, standard_spec, max_rated_power_kw, description) VALUES
('TYPE_2_AC', 'Type 2 AC (Mennekes)', 'AC', 'IEC 62196-2', 22.00, 'Standard AC connector for Indian electric cars and SUVs'),
('CCS2_DC', 'CCS2 DC Fast', 'DC', 'IEC 62196-3', 120.00, 'High-power DC fast charging standard for EV cars and buses'),
('BHARAT_AC001', 'Bharat AC-001 (15A Socket)', 'AC', 'AIS-138 / IEC 60309', 3.30, 'Standard 3.3 kW socket for 2W, 3W, and slow car charging'),
('BHARAT_DC001', 'Bharat DC-001 (GB/T)', 'DC', 'AIS-138 Part 2', 15.00, 'Low-voltage DC fast charger for compact EVs and fleet cars'),
('ATHER_LECCS', 'LECCS (Light EV Combined)', 'DC', 'IS 17017-2-6', 12.00, 'Indian unified fast-charging connector for electric two-wheelers'),
('TYPE_6_DC', 'Type 6 (3W/2W Light DC)', 'DC', 'IEC 62196-6', 6.00, 'Compact DC connector for electric scooters and auto-rickshaws'),
('INDUSTRIAL_16A', '16A 3-Pin Industrial Socket', 'AC', 'IS 1293', 3.30, 'Universal heavy-duty domestic/kirana socket for portable EV chargers');

-- Vehicle Manufacturers
INSERT INTO vehicle_manufacturers (name, country) VALUES
('Tata Motors', 'India'),
('MG Motor', 'India'),
('Mahindra Electric', 'India'),
('Hyundai', 'South Korea'),
('BYD', 'China'),
('Citroen', 'France'),
('Ather Energy', 'India'),
('Ola Electric', 'India'),
('TVS Motor', 'India'),
('Bajaj Auto', 'India'),
('Euler Motors', 'India'),
('Switch Mobility', 'India');

-- 15 Vehicle Models covering 2W, 3W, Car, Commercial, Bus
INSERT INTO vehicle_models (manufacturer_id, name, category, battery_capacity_wh, max_ac_power_w, max_dc_power_w, range_km, compatible_connector_codes) VALUES
((SELECT id FROM vehicle_manufacturers WHERE name='Tata Motors'), 'Nexon.ev Empowered+ LR', 'CAR', 40500, 7200, 50000, 465, ARRAY['TYPE_2_AC','CCS2_DC','BHARAT_AC001']),
((SELECT id FROM vehicle_manufacturers WHERE name='Tata Motors'), 'Tiago.ev XZ+ Tech Lux', 'CAR', 24000, 7200, 25000, 315, ARRAY['TYPE_2_AC','CCS2_DC','BHARAT_AC001']),
((SELECT id FROM vehicle_manufacturers WHERE name='Tata Motors'), 'Punch.ev Long Range', 'CAR', 35000, 7200, 50000, 421, ARRAY['TYPE_2_AC','CCS2_DC']),
((SELECT id FROM vehicle_manufacturers WHERE name='Tata Motors'), 'Tigor.ev Xpres-T Fleet', 'CAR', 26000, 3300, 25000, 315, ARRAY['TYPE_2_AC','CCS2_DC','BHARAT_DC001']),
((SELECT id FROM vehicle_manufacturers WHERE name='MG Motor'), 'ZS EV Exclusive Plus', 'CAR', 50300, 7400, 76000, 461, ARRAY['TYPE_2_AC','CCS2_DC']),
((SELECT id FROM vehicle_manufacturers WHERE name='MG Motor'), 'Comet EV Plush', 'CAR', 17300, 3300, 0, 230, ARRAY['TYPE_2_AC','BHARAT_AC001','INDUSTRIAL_16A']),
((SELECT id FROM vehicle_manufacturers WHERE name='Mahindra Electric'), 'XUV400 EL Pro', 'CAR', 39400, 7200, 50000, 456, ARRAY['TYPE_2_AC','CCS2_DC']),
((SELECT id FROM vehicle_manufacturers WHERE name='Hyundai'), 'IONIQ 5 Long Range', 'CAR', 72600, 11000, 150000, 631, ARRAY['TYPE_2_AC','CCS2_DC']),
((SELECT id FROM vehicle_manufacturers WHERE name='BYD'), 'Atto 3 Superior', 'CAR', 60480, 7000, 80000, 521, ARRAY['TYPE_2_AC','CCS2_DC']),
((SELECT id FROM vehicle_manufacturers WHERE name='Ather Energy'), '450X Gen 3 (3.7 kWh)', 'TWO_WHEELER', 3700, 700, 1500, 150, ARRAY['ATHER_LECCS','BHARAT_AC001','INDUSTRIAL_16A']),
((SELECT id FROM vehicle_manufacturers WHERE name='Ola Electric'), 'S1 Pro Gen 2', 'TWO_WHEELER', 4000, 750, 2500, 195, ARRAY['BHARAT_AC001','INDUSTRIAL_16A','TYPE_6_DC']),
((SELECT id FROM vehicle_manufacturers WHERE name='TVS Motor'), 'iQube ST', 'TWO_WHEELER', 5100, 950, 1500, 150, ARRAY['BHARAT_AC001','INDUSTRIAL_16A','ATHER_LECCS']),
((SELECT id FROM vehicle_manufacturers WHERE name='Bajaj Auto'), 'Chetak Premium', 'TWO_WHEELER', 3200, 800, 0, 126, ARRAY['BHARAT_AC001','INDUSTRIAL_16A']),
((SELECT id FROM vehicle_manufacturers WHERE name='Mahindra Electric'), 'Treo Zor EV 3W', 'THREE_WHEELER', 7370, 1500, 0, 130, ARRAY['BHARAT_AC001','INDUSTRIAL_16A']),
((SELECT id FROM vehicle_manufacturers WHERE name='Euler Motors'), 'HiLoad EV Commercial', 'COMMERCIAL', 12400, 3300, 6600, 170, ARRAY['BHARAT_AC001','TYPE_6_DC','INDUSTRIAL_16A']);

-- Commission Rules (1000 bps = 10%)
INSERT INTO commission_rules (code, name, station_type, commission_bps, gst_bps, active) VALUES
('DEFAULT_PLATFORM', 'Standard Marketplace Commission', NULL, 1000, 1800, TRUE),
('RURAL_PROMO', 'Rural & Kirana Host Incentive Rate', 'RURAL_KIRANA', 700, 1800, TRUE),
('HIGHWAY_PARTNER', 'Highway Corridor Partner Rate', 'HIGHWAY_DHABA', 900, 1800, TRUE),
('COMMERCIAL_HUB', 'Commercial Fast Hub Rate', 'COMMERCIAL', 1200, 1800, TRUE);

-- System Settings
INSERT INTO system_settings (setting_key, setting_value, value_type, category, description) VALUES
('platform.name', 'QuickCharge', 'STRING', 'BRAND', 'Platform display name'),
('platform.founder', 'Rahat Jamal Beldar', 'STRING', 'BRAND', 'Founder name'),
('platform.market', 'Pune, Maharashtra, India', 'STRING', 'GENERAL', 'Initial launch market'),
('platform.currency', 'INR', 'STRING', 'FINANCE', 'Primary platform currency'),
('platform.timezone', 'Asia/Kolkata', 'STRING', 'GENERAL', 'Display timezone'),
('commission.default_bps', '1000', 'INT', 'FINANCE', 'Default platform commission in basis points (10%)'),
('booking.grace_period_minutes', '15', 'INT', 'BOOKING', 'Minutes after start time before auto no-show'),
('booking.free_cancel_minutes', '30', 'INT', 'BOOKING', 'Free cancellation cutoff before start time'),
('payment.provider', 'MOCK', 'STRING', 'FINANCE', 'Active payment gateway adapter'),
('device.heartbeat_timeout_seconds', '120', 'INT', 'IOT', 'Seconds before device is marked offline'),
('map.default_center_lat', '18.5904', 'DECIMAL', 'MAP', 'Default map center latitude (Pune/PCMC)'),
('map.default_center_lng', '73.7997', 'DECIMAL', 'MAP', 'Default map center longitude (Pune/PCMC)'),
('map.default_radius_km', '25', 'INT', 'MAP', 'Default nearby search radius in km');

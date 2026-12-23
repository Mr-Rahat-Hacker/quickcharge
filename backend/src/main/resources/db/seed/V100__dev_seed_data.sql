-- V100: Development-Only Seed Data (Loaded only under Spring profile 'dev')
-- Generates realistic fictional Pune/Maharashtra EV ecosystem records:
--   8 role demo accounts + 50 EV drivers + 20 charging hosts
--   40 charging stations, 60+ ports, 40 devices (5 offline, 2 faulted)
--   100 bookings, 75 completed charging sessions, 75 payments, invoices, ledger & host earnings
--   10 pending host applications, 5 field inspection requests, 5 support tickets, 3 disputes
-- Demo password for ALL seeded dev accounts: QuickCharge@2026

DO $$
DECLARE
    v_pwd TEXT := '$2a$12$eImiTXuWVxfM37uY4JANjQ=='; -- placeholder replaced immediately below via pgcrypto crypt()
    v_admin_id UUID;
    v_super_admin_id UUID;
    v_verifier_id UUID;
    v_tech_id UUID;
    v_finance_id UUID;
    v_support_id UUID;
    v_demo_driver_id UUID;
    v_demo_host_id UUID;
    v_role_driver UUID;
    v_role_host UUID;
    v_role_admin UUID;
    v_role_super UUID;
    v_role_verifier UUID;
    v_role_tech UUID;
    v_role_finance UUID;
    v_role_support UUID;
    v_driver_ids UUID[] := ARRAY[]::UUID[];
    v_host_user_ids UUID[] := ARRAY[]::UUID[];
    v_host_profile_ids UUID[] := ARRAY[]::UUID[];
    v_station_ids UUID[] := ARRAY[]::UUID[];
    v_port_ids UUID[] := ARRAY[]::UUID[];
    v_device_ids UUID[] := ARRAY[]::UUID[];
    v_vehicle_ids UUID[] := ARRAY[]::UUID[];
    v_conn_type2 UUID;
    v_conn_ccs2 UUID;
    v_conn_ac001 UUID;
    v_conn_leccs UUID;
    v_conn_16a UUID;
    v_i INT;
    v_j INT;
    v_uid UUID;
    v_hpid UUID;
    v_sid UUID;
    v_did UUID;
    v_pid UUID;
    v_vid UUID;
    v_bid UUID;
    v_sess_id UUID;
    v_pay_ord_id UUID;
    v_pay_id UUID;
    v_inv_id UUID;
    v_earn_id UUID;
    v_app_id UUID;
    v_vr_id UUID;
    v_settle_id UUID;
    v_lat DOUBLE PRECISION;
    v_lng DOUBLE PRECISION;
    v_area TEXT;
    v_city TEXT;
    v_corridor TEXT;
    v_stype TEXT;
    v_tariff BIGINT;
    v_energy BIGINT;
    v_gross BIGINT;
    v_comm BIGINT;
    v_host_net BIGINT;
    v_dev_status TEXT;
    v_port_status TEXT;
    v_img TEXT;
    v_model_rec RECORD;
    v_first_names TEXT[] := ARRAY['Aarav','Vivaan','Aditya','Rohan','Sneha','Priya','Neha','Siddharth','Omkar','Tanvi','Karan','Meera','Rutuja','Pratik','Anjali','Sagar','Komal','Nikhil','Pooja','Harsh','Tejas','Shraddha','Abhishek','Swati','Mayur'];
    v_last_names TEXT[] := ARRAY['Kulkarni','Deshmukh','Patil','Joshi','Shinde','Jadhav','Pawar','Gaikwad','More','Bhosale','Chavan','Kale','Sawant','Gokhale','Naik','Kadam','Salunkhe','Apte','Rane','Thorat'];
    v_areas TEXT[] := ARRAY[
        'Shivajinagar','Kothrud','Baner','Wakad','Hinjawadi Phase 1','Hinjawadi Phase 2','Hinjawadi Phase 3',
        'Pimpri','Chinchwad','Akurdi','Nigdi','Kharadi','Viman Nagar','Aundh','Balewadi',
        'Chakan MIDC','Talegaon Dabhade','Lonavala','Kamshet','Dehu Road',
        'Pashan','Hadapsar','Magarpatta','Camp','Swargate',
        'Ravet','Moshi','Bhosari','Khed','Shirur',
        'Mulshi','Lavasa Road','Uruli Kanchan','Loni Kalbhor','Saswad',
        'Somatane Toll Plaza','Wadgaon Maval','Alandi','Narayangaon','Manchar'
    ];
    v_cities TEXT[] := ARRAY[
        'Pune','Pune','Pune','Pimpri-Chinchwad','Pune','Pune','Pune',
        'Pimpri-Chinchwad','Pimpri-Chinchwad','Pimpri-Chinchwad','Pimpri-Chinchwad','Pune','Pune','Pune','Pune',
        'Chakan','Talegaon','Lonavala','Maval','Pimpri-Chinchwad',
        'Pune','Pune','Pune','Pune','Pune',
        'Pimpri-Chinchwad','Pimpri-Chinchwad','Pimpri-Chinchwad','Khed','Shirur',
        'Mulshi','Pune','Pune','Pune','Purandar',
        'Maval','Maval','Pune','Junnar','Ambegaon'
    ];
    v_lats DOUBLE PRECISION[] := ARRAY[
        18.5308,18.5074,18.5590,18.5987,18.5913,18.5961,18.5793,
        18.6298,18.6279,18.6492,18.6517,18.5515,18.5679,18.5580,18.5726,
        18.7606,18.7351,18.7546,18.7628,18.6806,
        18.5413,18.5089,18.5158,18.5136,18.5018,
        18.6480,18.6742,18.6261,18.8548,18.8286,
        18.5011,18.4850,18.4852,18.4820,18.3426,
        18.7052,18.7385,18.6770,19.1207,19.0053
    ];
    v_lngs DOUBLE PRECISION[] := ARRAY[
        73.8475,73.8077,73.7868,73.7628,73.7389,73.7147,73.6860,
        73.7997,73.7850,73.7675,73.7640,73.9348,73.9143,73.8075,73.7761,
        73.8636,73.6756,73.4062,73.5535,73.7310,
        73.7924,73.9259,73.9272,73.8780,73.8636,
        73.7510,73.8510,73.8475,73.8884,74.3792,
        73.5162,73.6200,74.0110,74.0220,74.0315,
        73.6730,73.6350,73.8980,73.9756,73.9410
    ];
    v_station_names TEXT[] := ARRAY[
        'FC Road GreenCharge Hub','Kothrud Heritage Bungalow EV','Baner Highway Smart Point','Wakad Orbit Society Chargers','Hinjawadi InfoPark DC Hub',
        'Hinjawadi TechPlaza Fast Bay','Megapolis EcoCharge Station','Pimpri Central Commercial Hub','Chinchwad Link Road EV Point','Akurdi Station Smart Plug',
        'Nigdi Pradhikaran Home Charger','Kharadi EON Fast Charge Plaza','Viman Nagar SkyDeck EV Hub','Aundh Westend Courtyard EV','Balewadi High Street Chargers',
        'Chakan MIDC Fleet Charge Hub','Talegaon Sahyadri Rest Stop EV','Lonavala Expressway Solar Hub','Kamshet Ghats Highway Dhaba EV','Dehu Road Bypass Highway Point',
        'Pashan Valley Eco Residency','Hadapsar Gadital Plaza EV','Magarpatta CyberCharge Bay','Pune Camp Boutique Hotel EV','Swargate Bus Corridor Charge',
        'Ravet Expressway Corner EV','Moshi Nashik Highway Dhaba EV','Bhosari Industrial Charge Yard','Khed Rural Kirana EV Point','Shirur Farmers Solar EV Stop',
        'Mulshi Lakeview Tea Stall EV','Pirangut Valley Roadside EV','Uruli Kanchan Agro EV Point','Loni Kalbhor Highway Tea EV','Saswad Fort Road Kirana EV',
        'Somatane Toll Plaza Express DC','Wadgaon Maval Highway Hub','Alandi Pilgrim Parking EV','Narayangaon Grape Farm EV','Manchar Nashik Highway EV'
    ];
    v_stypes TEXT[] := ARRAY[
        'COMMERCIAL','RESIDENTIAL','COMMERCIAL','SOCIETY','PUBLIC_HUB',
        'OFFICE','SOCIETY','SHOPPING_CENTRE','COMMERCIAL','RESIDENTIAL',
        'RESIDENTIAL','PUBLIC_HUB','SHOPPING_CENTRE','HOTEL','COMMERCIAL',
        'COMMERCIAL','HIGHWAY_RESTAURANT','HIGHWAY_DHABA','HIGHWAY_DHABA','HIGHWAY_RESTAURANT',
        'SOCIETY','COMMERCIAL','OFFICE','HOTEL','PUBLIC_HUB',
        'RESIDENTIAL','HIGHWAY_DHABA','COMMERCIAL','RURAL_KIRANA','FARM',
        'TEA_STALL','TEA_STALL','FARM','TEA_STALL','RURAL_KIRANA',
        'HIGHWAY_RESTAURANT','HIGHWAY_DHABA','PUBLIC_HUB','FARM','HIGHWAY_DHABA'
    ];
    v_images TEXT[] := ARRAY[
        '/assets/images/hero-pune-ev.jpg',
        '/assets/images/urban-society.jpg',
        '/assets/images/highway-dhaba.jpg',
        '/assets/images/rural-kirana.jpg',
        '/assets/images/commercial-hub.jpg',
        '/assets/images/smart-wallbox.jpg'
    ];
    v_started TIMESTAMPTZ;
    v_ended TIMESTAMPTZ;
BEGIN
    -- Generate valid BCrypt hash for 'QuickCharge@2026' using pgcrypto
    v_pwd := crypt('QuickCharge@2026', gen_salt('bf', 10));

    SELECT id INTO v_role_super FROM roles WHERE code = 'SUPER_ADMIN';
    SELECT id INTO v_role_admin FROM roles WHERE code = 'ADMIN';
    SELECT id INTO v_role_driver FROM roles WHERE code = 'EV_DRIVER';
    SELECT id INTO v_role_host FROM roles WHERE code = 'CHARGING_HOST';
    SELECT id INTO v_role_verifier FROM roles WHERE code = 'FIELD_VERIFIER';
    SELECT id INTO v_role_tech FROM roles WHERE code = 'TECHNICIAN';
    SELECT id INTO v_role_finance FROM roles WHERE code = 'FINANCE_EXECUTIVE';
    SELECT id INTO v_role_support FROM roles WHERE code = 'SUPPORT_EXECUTIVE';

    SELECT id INTO v_conn_type2 FROM connector_types WHERE code = 'TYPE_2_AC';
    SELECT id INTO v_conn_ccs2 FROM connector_types WHERE code = 'CCS2_DC';
    SELECT id INTO v_conn_ac001 FROM connector_types WHERE code = 'BHARAT_AC001';
    SELECT id INTO v_conn_leccs FROM connector_types WHERE code = 'ATHER_LECCS';
    SELECT id INTO v_conn_16a FROM connector_types WHERE code = 'INDUSTRIAL_16A';

    -- Core Demo Role Accounts
    INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
    VALUES ('superadmin@quickcharge.in', '+919820000001', v_pwd, 'Rahat Jamal Beldar', 'ACTIVE', TRUE, TRUE)
    RETURNING id INTO v_super_admin_id;
    INSERT INTO user_roles (user_id, role_id) VALUES (v_super_admin_id, v_role_super), (v_super_admin_id, v_role_admin);

    INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
    VALUES ('admin@quickcharge.in', '+919820000002', v_pwd, 'Ananya Deshmukh', 'ACTIVE', TRUE, TRUE)
    RETURNING id INTO v_admin_id;
    INSERT INTO user_roles (user_id, role_id) VALUES (v_admin_id, v_role_admin);

    INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
    VALUES ('verifier@quickcharge.in', '+919820000003', v_pwd, 'Vikram Kulkarni', 'ACTIVE', TRUE, TRUE)
    RETURNING id INTO v_verifier_id;
    INSERT INTO user_roles (user_id, role_id) VALUES (v_verifier_id, v_role_verifier);

    INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
    VALUES ('technician@quickcharge.in', '+919820000004', v_pwd, 'Mahesh Shinde', 'ACTIVE', TRUE, TRUE)
    RETURNING id INTO v_tech_id;
    INSERT INTO user_roles (user_id, role_id) VALUES (v_tech_id, v_role_tech);

    INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
    VALUES ('finance@quickcharge.in', '+919820000005', v_pwd, 'Kavita Joshi', 'ACTIVE', TRUE, TRUE)
    RETURNING id INTO v_finance_id;
    INSERT INTO user_roles (user_id, role_id) VALUES (v_finance_id, v_role_finance);

    INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
    VALUES ('support@quickcharge.in', '+919820000006', v_pwd, 'Rakesh Patil', 'ACTIVE', TRUE, TRUE)
    RETURNING id INTO v_support_id;
    INSERT INTO user_roles (user_id, role_id) VALUES (v_support_id, v_role_support);

    -- 50 EV Drivers (driver@quickcharge.in is #1)
    FOR v_i IN 1..50 LOOP
        INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
        VALUES (
            CASE WHEN v_i = 1 THEN 'driver@quickcharge.in' ELSE 'driver' || v_i || '@demo.quickcharge.in' END,
            '+9198210' || lpad(v_i::TEXT, 5, '0'),
            v_pwd,
            CASE WHEN v_i = 1 THEN 'Aarav Kulkarni'
                 ELSE v_first_names[((v_i - 1) % array_length(v_first_names, 1)) + 1] || ' ' ||
                      v_last_names[((v_i * 3) % array_length(v_last_names, 1)) + 1]
            END,
            'ACTIVE', TRUE, TRUE
        ) RETURNING id INTO v_uid;

        INSERT INTO user_roles (user_id, role_id) VALUES (v_uid, v_role_driver);
        INSERT INTO driver_profiles (user_id, wallet_balance_paise) VALUES (v_uid, 250000);
        INSERT INTO notification_preferences (user_id) VALUES (v_uid);
        v_driver_ids := array_append(v_driver_ids, v_uid);
        IF v_i = 1 THEN v_demo_driver_id := v_uid; END IF;

        -- Give every driver a vehicle from our 15 seeded models (driver #1 gets Nexon.ev car)
        IF v_i = 1 THEN
            SELECT * INTO v_model_rec FROM vehicle_models WHERE name LIKE 'Nexon.ev%' LIMIT 1;
        ELSE
            SELECT * INTO v_model_rec FROM vehicle_models
            ORDER BY name OFFSET ((v_i - 1) % 15) LIMIT 1;
        END IF;

        INSERT INTO vehicles (
            user_id, model_id, manufacturer_name, model_name, category,
            registration_number, battery_capacity_wh, max_ac_power_w, max_dc_power_w, is_default
        ) VALUES (
            v_uid, v_model_rec.id,
            (SELECT name FROM vehicle_manufacturers WHERE id = v_model_rec.manufacturer_id),
            v_model_rec.name, v_model_rec.category,
            'MH12EV' || lpad(v_i::TEXT, 4, '0'),
            v_model_rec.battery_capacity_wh, v_model_rec.max_ac_power_w, v_model_rec.max_dc_power_w, TRUE
        ) RETURNING id INTO v_vid;

        INSERT INTO vehicle_connectors (vehicle_id, connector_type_id)
        SELECT v_vid, ct.id FROM connector_types ct WHERE ct.code = ANY(v_model_rec.compatible_connector_codes);

        v_vehicle_ids := array_append(v_vehicle_ids, v_vid);
    END LOOP;

    -- Give demo driver a second vehicle (Ather 450X) for compatibility testing
    SELECT * INTO v_model_rec FROM vehicle_models WHERE name LIKE '450X%' LIMIT 1;
    INSERT INTO vehicles (
        user_id, model_id, manufacturer_name, model_name, category,
        registration_number, battery_capacity_wh, max_ac_power_w, max_dc_power_w, nickname, is_default
    ) VALUES (
        v_demo_driver_id, v_model_rec.id, 'Ather Energy', v_model_rec.name, 'TWO_WHEELER',
        'MH14EV9901', v_model_rec.battery_capacity_wh, v_model_rec.max_ac_power_w, v_model_rec.max_dc_power_w,
        'Daily Commuter Scooter', FALSE
    ) RETURNING id INTO v_vid;
    INSERT INTO vehicle_connectors (vehicle_id, connector_type_id)
    SELECT v_vid, ct.id FROM connector_types ct WHERE ct.code = ANY(v_model_rec.compatible_connector_codes);

    -- 20 Charging Hosts (host@quickcharge.in is #1)
    FOR v_i IN 1..20 LOOP
        INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
        VALUES (
            CASE WHEN v_i = 1 THEN 'host@quickcharge.in' ELSE 'host' || v_i || '@demo.quickcharge.in' END,
            '+9198220' || lpad(v_i::TEXT, 5, '0'),
            v_pwd,
            CASE WHEN v_i = 1 THEN 'Rajeshree Sawant'
                 ELSE v_first_names[((v_i + 4) % array_length(v_first_names, 1)) + 1] || ' ' ||
                      v_last_names[((v_i * 2) % array_length(v_last_names, 1)) + 1]
            END,
            'ACTIVE', TRUE, TRUE
        ) RETURNING id INTO v_uid;

        -- Also allow demo host to act as EV driver
        INSERT INTO user_roles (user_id, role_id) VALUES (v_uid, v_role_host), (v_uid, v_role_driver);
        INSERT INTO driver_profiles (user_id) VALUES (v_uid);
        INSERT INTO notification_preferences (user_id) VALUES (v_uid);

        INSERT INTO host_profiles (user_id, host_type, business_name, business_category, verification_status, average_rating)
        VALUES (
            v_uid,
            CASE WHEN v_i % 3 = 0 THEN 'INDIVIDUAL' ELSE 'BUSINESS' END,
            CASE WHEN v_i = 1 THEN 'Sawant Green Energy Spaces' ELSE 'Pune EV Host #' || v_i END,
            CASE WHEN v_i % 5 = 0 THEN 'HIGHWAY_DHABA' WHEN v_i % 4 = 0 THEN 'KIRANA_STORE' WHEN v_i % 3 = 0 THEN 'INDIVIDUAL' ELSE 'COMMERCIAL_BUILDING' END,
            'VERIFIED',
            ROUND((4.1 + (v_i % 9) * 0.1)::NUMERIC, 2)
        ) RETURNING id INTO v_hpid;

        INSERT INTO host_bank_references (host_profile_id, account_holder_name, bank_name, masked_account_number, ifsc_code, upi_reference, verified)
        VALUES (
            v_hpid,
            CASE WHEN v_i = 1 THEN 'Rajeshree Sawant' ELSE 'Host Account ' || v_i END,
            CASE WHEN v_i % 2 = 0 THEN 'HDFC Bank' ELSE 'State Bank of India' END,
            'XXXX-XXXX-' || lpad((1200 + v_i)::TEXT, 4, '0'),
            CASE WHEN v_i % 2 = 0 THEN 'HDFC0000148' ELSE 'SBIN0004567' END,
            'qchost' || v_i || '@upi',
            TRUE
        );

        v_host_user_ids := array_append(v_host_user_ids, v_uid);
        v_host_profile_ids := array_append(v_host_profile_ids, v_hpid);
        IF v_i = 1 THEN v_demo_host_id := v_uid; END IF;
    END LOOP;

    -- 40 Charging Stations across Pune, PCMC, Highways & Rural Pune
    FOR v_i IN 1..40 LOOP
        v_hpid := v_host_profile_ids[((v_i - 1) % 20) + 1];
        v_area := v_areas[v_i];
        v_city := v_cities[v_i];
        v_lat := v_lats[v_i];
        v_lng := v_lngs[v_i];
        v_stype := v_stypes[v_i];
        v_corridor := CASE
            WHEN v_i IN (17,18,19,20,36,37) THEN 'Pune-Mumbai Highway'
            WHEN v_i IN (16,27,29,39,40) THEN 'Pune-Nashik Highway'
            WHEN v_i IN (28,30,31,32,33,34,35,38) THEN 'Rural Pune'
            ELSE 'Pune Metro'
        END;
        v_tariff := 1100 + ((v_i * 75) % 900); -- ₹11.00 to ₹19.75/kWh
        v_img := CASE
            WHEN v_stype = 'RESIDENTIAL' THEN '/assets/images/hero-pune-ev.jpg'
            WHEN v_stype = 'SOCIETY' THEN '/assets/images/urban-society.jpg'
            WHEN v_stype IN ('HIGHWAY_DHABA','HIGHWAY_RESTAURANT') THEN '/assets/images/highway-dhaba.jpg'
            WHEN v_stype IN ('RURAL_KIRANA','TEA_STALL','FARM') THEN '/assets/images/rural-kirana.jpg'
            WHEN v_stype IN ('COMMERCIAL','PUBLIC_HUB','OFFICE','SHOPPING_CENTRE') THEN '/assets/images/commercial-hub.jpg'
            ELSE '/assets/images/smart-wallbox.jpg'
        END;

        INSERT INTO charging_stations (
            station_code, host_profile_id, name, slug, description, station_type, status,
            is_verified, is_private_residential, is_open_24x7, has_solar,
            address_line, area, city, district, state, pin_code,
            location, approximate_location, corridor_tag,
            opening_time, closing_time, contact_display_name, contact_phone_masked,
            supported_categories, average_rating, total_reviews,
            parking_fee_paise, service_fee_paise, base_tariff_paise_per_kwh,
            primary_image_url, published_at
        ) VALUES (
            'QC-PNQ-' || lpad(v_i::TEXT, 3, '0'),
            v_hpid,
            v_station_names[v_i],
            lower(regexp_replace(v_station_names[v_i], '[^a-zA-Z0-9]+', '-', 'g')) || '-' || v_i,
            'Verified QuickCharge station in ' || v_area || ', ' || v_city || '. Clean parking bay, transparent meter billing, and reliable connectivity for ' || v_corridor || ' commuters.',
            v_stype,
            CASE WHEN v_i IN (39,40) THEN 'OFFLINE' ELSE 'ACTIVE' END,
            TRUE,
            (v_stype = 'RESIDENTIAL'),
            (v_i % 3 <> 0),
            (v_i % 4 = 0 OR v_stype IN ('HIGHWAY_DHABA','FARM')),
            'Plot ' || (10 + v_i) || ', Main Road, ' || v_area,
            v_area, v_city, 'Pune', 'Maharashtra', '411' || lpad(((v_i * 3) % 90 + 1)::TEXT, 3, '0'),
            ST_SetSRID(ST_MakePoint(v_lng, v_lat), 4326),
            -- Offset residential exact pin by ~350m for privacy
            ST_SetSRID(ST_MakePoint(v_lng + CASE WHEN v_stype='RESIDENTIAL' THEN 0.003 ELSE 0 END,
                                     v_lat + CASE WHEN v_stype='RESIDENTIAL' THEN 0.002 ELSE 0 END), 4326),
            v_corridor,
            CASE WHEN v_i % 3 = 0 THEN '06:00'::TIME ELSE '00:00'::TIME END,
            CASE WHEN v_i % 3 = 0 THEN '23:00'::TIME ELSE '23:59'::TIME END,
            'Host Partner ' || v_area,
            '+91-98XXX-XX' || lpad(v_i::TEXT, 2, '0'),
            CASE WHEN v_stype IN ('RURAL_KIRANA','TEA_STALL') THEN ARRAY['TWO_WHEELER','THREE_WHEELER','CAR']
                 ELSE ARRAY['CAR','TWO_WHEELER','THREE_WHEELER','COMMERCIAL'] END,
            ROUND((4.0 + (v_i % 10) * 0.1)::NUMERIC, 2),
            3 + (v_i % 18),
            CASE WHEN v_i % 5 = 0 THEN 2000 ELSE 0 END,
            500,
            v_tariff,
            v_img,
            NOW() - INTERVAL '45 days'
        ) RETURNING id INTO v_sid;

        v_station_ids := array_append(v_station_ids, v_sid);

        -- Amenities
        INSERT INTO station_amenities (station_id, amenity_code, label) VALUES (v_sid, 'PARKING', 'Dedicated Parking');
        IF v_i % 2 = 0 THEN INSERT INTO station_amenities (station_id, amenity_code, label) VALUES (v_sid, 'CCTV', 'CCTV Surveillance'); END IF;
        IF v_stype IN ('HIGHWAY_DHABA','HIGHWAY_RESTAURANT','HOTEL') THEN
            INSERT INTO station_amenities (station_id, amenity_code, label) VALUES (v_sid, 'RESTAURANT', 'Food & Restaurant');
            INSERT INTO station_amenities (station_id, amenity_code, label) VALUES (v_sid, 'WASHROOM', 'Clean Washroom');
            INSERT INTO station_amenities (station_id, amenity_code, label) VALUES (v_sid, 'WAITING_LOUNGE', 'Waiting Lounge');
        END IF;
        IF v_i % 3 = 0 THEN INSERT INTO station_amenities (station_id, amenity_code, label) VALUES (v_sid, 'WIFI', 'Free Wi-Fi'); END IF;
        IF v_i % 4 = 0 OR v_stype IN ('HIGHWAY_DHABA','FARM') THEN
            INSERT INTO station_amenities (station_id, amenity_code, label) VALUES (v_sid, 'SOLAR_CHARGING', 'Solar Assisted');
        END IF;
        IF v_stype IN ('RURAL_KIRANA','TEA_STALL') THEN
            INSERT INTO station_amenities (station_id, amenity_code, label) VALUES (v_sid, 'TEA_STALL', 'Tea & Refreshments');
        END IF;

        -- Station images & availability
        INSERT INTO station_images (station_id, image_url, caption, sort_order, is_primary) VALUES
        (v_sid, v_img, v_station_names[v_i] || ' Charging Bay', 1, TRUE),
        (v_sid, '/assets/images/smart-wallbox.jpg', 'QuickCharge Smart Charger Unit', 2, FALSE);

        FOR v_j IN 1..7 LOOP
            INSERT INTO station_availability (station_id, day_of_week, is_open, open_time, close_time)
            VALUES (v_sid, v_j, TRUE, '00:00'::TIME, '23:59'::TIME);
        END LOOP;

        INSERT INTO station_tariffs (station_id, name, price_paise_per_kwh, parking_fee_paise, service_fee_paise)
        VALUES (v_sid, 'Standard Tariff', v_tariff, CASE WHEN v_i % 5 = 0 THEN 2000 ELSE 0 END, 500);

        -- Device status: exactly 5 OFFLINE (36..40 -> wait 34,35,38,39,40) and 2 FAULTED (32,33)
        v_dev_status := CASE
            WHEN v_i IN (34,35,38,39,40) THEN 'OFFLINE'
            WHEN v_i IN (32,33) THEN 'FAULTED'
            ELSE 'ONLINE'
        END;

        INSERT INTO charging_devices (
            device_code, station_id, manufacturer, model, serial_number, protocol,
            rated_power_w, online_status, is_simulated, last_heartbeat_at, last_meter_wh, temperature_c
        ) VALUES (
            'QC-DEV-' || lpad(v_i::TEXT, 3, '0'),
            v_sid,
            CASE WHEN v_i % 2 = 0 THEN 'QuickCharge Systems' ELSE 'Exicom EVSE' END,
            CASE WHEN v_i % 3 = 0 THEN 'QC-DC60 Fast' WHEN v_i % 2 = 0 THEN 'QC-AC22 Smart' ELSE 'QC-AC7.4 Lite' END,
            'SN-QC2026-' || lpad(v_i::TEXT, 4, '0'),
            'SIMULATED_MQTT',
            CASE WHEN v_i % 3 = 0 THEN 60000 WHEN v_i % 2 = 0 THEN 22000 ELSE 7400 END,
            v_dev_status,
            TRUE,
            CASE WHEN v_dev_status = 'OFFLINE' THEN NOW() - INTERVAL '3 hours' ELSE NOW() - INTERVAL '25 seconds' END,
            125000 + (v_i * 4500),
            CASE WHEN v_dev_status = 'FAULTED' THEN 68.5 ELSE 32.5 + (v_i % 8) END
        ) RETURNING id INTO v_did;

        v_device_ids := array_append(v_device_ids, v_did);

        IF v_dev_status = 'FAULTED' THEN
            INSERT INTO device_faults (device_id, fault_code, description, severity, status)
            VALUES (v_did, 'ERR_OVER_TEMP', 'Elevated internal contactor temperature detected during self-check', 'HIGH', 'OPEN');
        END IF;

        -- Ports: 2 ports for first 20 stations, 1 port for remaining 20 = 60 ports exact!
        v_port_status := CASE
            WHEN v_dev_status = 'OFFLINE' THEN 'OFFLINE'
            WHEN v_dev_status = 'FAULTED' THEN 'FAULT'
            WHEN v_i IN (3, 8, 14) THEN 'OCCUPIED'
            WHEN v_i IN (5, 11) THEN 'RESERVED'
            ELSE 'AVAILABLE'
        END;

        INSERT INTO charging_ports (station_id, device_id, connector_type_id, port_number, port_label, current_type, max_power_w, status)
        VALUES (
            v_sid, v_did,
            CASE WHEN v_i % 3 = 0 THEN v_conn_ccs2 WHEN v_stype IN ('RURAL_KIRANA','TEA_STALL') THEN v_conn_ac001 ELSE v_conn_type2 END,
            1, 'Port A',
            CASE WHEN v_i % 3 = 0 THEN 'DC' ELSE 'AC' END,
            CASE WHEN v_i % 3 = 0 THEN 60000 WHEN v_i % 2 = 0 THEN 22000 ELSE 7400 END,
            v_port_status
        ) RETURNING id INTO v_pid;
        v_port_ids := array_append(v_port_ids, v_pid);

        IF v_i <= 20 THEN
            INSERT INTO charging_ports (station_id, device_id, connector_type_id, port_number, port_label, current_type, max_power_w, status)
            VALUES (
                v_sid, v_did,
                CASE WHEN v_i % 2 = 0 THEN v_conn_leccs ELSE v_conn_ac001 END,
                2, 'Port B (2W/3W)',
                CASE WHEN v_i % 2 = 0 THEN 'DC' ELSE 'AC' END,
                CASE WHEN v_i % 2 = 0 THEN 12000 ELSE 3300 END,
                'AVAILABLE'
            ) RETURNING id INTO v_pid;
            v_port_ids := array_append(v_port_ids, v_pid);
        END IF;
    END LOOP;

    -- Favourite stations for demo driver
    INSERT INTO favourite_stations (user_id, station_id) VALUES
    (v_demo_driver_id, v_station_ids[1]),
    (v_demo_driver_id, v_station_ids[5]),
    (v_demo_driver_id, v_station_ids[18]);

    -- 100 Bookings (75 COMPLETED with sessions+payments+invoices, 15 CONFIRMED upcoming, 10 CANCELLED)
    FOR v_i IN 1..100 LOOP
        v_uid := CASE WHEN v_i <= 10 THEN v_demo_driver_id ELSE v_driver_ids[((v_i - 1) % 50) + 1] END;
        v_sid := v_station_ids[((v_i - 1) % 30) + 1];
        v_vid := v_vehicle_ids[((v_i - 1) % 50) + 1];
        SELECT id, device_id INTO v_pid, v_did FROM charging_ports WHERE station_id = v_sid ORDER BY port_number LIMIT 1;
        SELECT base_tariff_paise_per_kwh, host_profile_id INTO v_tariff, v_hpid FROM charging_stations WHERE id = v_sid;

        IF v_i <= 75 THEN
            v_started := NOW() - ((v_i * 7) || ' hours')::INTERVAL;
            v_ended := v_started + INTERVAL '55 minutes';
            v_energy := 4000 + ((v_i * 850) % 24000); -- 4 to 28 kWh in Wh
            v_gross := ((v_energy * v_tariff) / 1000) + 500;
            v_comm := (v_gross * 1000) / 10000;
            v_host_net := v_gross - v_comm;

            INSERT INTO bookings (
                booking_reference, driver_user_id, station_id, port_id, vehicle_id,
                start_time, end_time, status, agreed_tariff_paise_per_kwh, agreed_service_fee_paise,
                agreed_commission_bps, estimated_energy_wh, estimated_amount_paise, qr_code_token, checked_in_at
            ) VALUES (
                'QCBK-' || lpad(v_i::TEXT, 5, '0'), v_uid, v_sid, v_pid, v_vid,
                v_started, v_ended, 'COMPLETED', v_tariff, 500, 1000, v_energy, v_gross,
                'QR-QCBK-' || v_i || '-' || substr(md5(v_i::TEXT), 1, 8), v_started
            ) RETURNING id INTO v_bid;

            INSERT INTO charging_sessions (
                session_reference, booking_id, driver_user_id, host_profile_id, station_id, port_id, device_id, vehicle_id,
                status, authorized_at, started_at, ended_at,
                initial_meter_wh, current_meter_wh, final_meter_wh, energy_consumed_wh,
                estimated_soc_start, estimated_soc_current, current_power_w,
                agreed_tariff_paise_per_kwh, agreed_service_fee_paise, agreed_commission_bps,
                energy_amount_paise, gross_amount_paise, platform_commission_paise, host_settlement_paise,
                stop_reason, reconciled, last_synced_at
            ) VALUES (
                'QCS-' || lpad(v_i::TEXT, 5, '0'), v_bid, v_uid, v_hpid, v_sid, v_pid, v_did, v_vid,
                'COMPLETED', v_started, v_started, v_ended,
                100000 + (v_i * 1000), 100000 + (v_i * 1000) + v_energy, 100000 + (v_i * 1000) + v_energy, v_energy,
                28.00, 82.00, 0,
                v_tariff, 500, 1000,
                (v_energy * v_tariff) / 1000, v_gross, v_comm, v_host_net,
                'TARGET_REACHED', TRUE, v_ended
            ) RETURNING id INTO v_sess_id;

            -- Sample meter readings for session
            INSERT INTO meter_readings (event_id, session_id, device_id, sequence_number, meter_wh, delta_wh, power_w, voltage_v, current_a, temperature_c, estimated_soc_percent, source, recorded_at) VALUES
            ('MR-' || v_i || '-1', v_sess_id, v_did, 1, 100000 + (v_i * 1000), 0, 7200, 231.2, 31.1, 33.4, 28.0, 'SIMULATED_DEVICE', v_started),
            ('MR-' || v_i || '-2', v_sess_id, v_did, 2, 100000 + (v_i * 1000) + (v_energy / 2), v_energy / 2, 7100, 229.8, 30.9, 36.1, 55.0, 'SIMULATED_DEVICE', v_started + INTERVAL '27 minutes'),
            ('MR-' || v_i || '-3', v_sess_id, v_did, 3, 100000 + (v_i * 1000) + v_energy, v_energy / 2, 0, 230.0, 0.0, 34.0, 82.0, 'SIMULATED_DEVICE', v_ended);

            INSERT INTO payment_orders (order_reference, provider, provider_order_id, user_id, session_id, booking_id, amount_paise, status, payment_method)
            VALUES ('QCORD-' || lpad(v_i::TEXT, 5, '0'), 'MOCK', 'mock_ord_' || v_i, v_uid, v_sess_id, v_bid, v_gross, 'PAID',
                    CASE WHEN v_i % 3 = 0 THEN 'CREDIT_CARD' WHEN v_i % 5 = 0 THEN 'NET_BANKING' ELSE 'UPI' END)
            RETURNING id INTO v_pay_ord_id;

            INSERT INTO payments (
                payment_reference, payment_order_id, provider, provider_payment_id, user_id, session_id, booking_id,
                host_profile_id, station_id, method, gross_amount_paise, platform_commission_paise, host_settlement_paise,
                status, paid_at, reconciled
            ) VALUES (
                'QCPAY-' || lpad(v_i::TEXT, 5, '0'), v_pay_ord_id, 'MOCK', 'mock_pay_' || v_i, v_uid, v_sess_id, v_bid,
                v_hpid, v_sid,
                CASE WHEN v_i % 3 = 0 THEN 'CREDIT_CARD' WHEN v_i % 5 = 0 THEN 'NET_BANKING' ELSE 'UPI' END,
                v_gross, v_comm, v_host_net, 'SUCCESS', v_ended + INTERVAL '2 minutes', TRUE
            ) RETURNING id INTO v_pay_id;

            INSERT INTO invoices (
                invoice_number, payment_id, session_id, user_id, host_profile_id, station_id,
                energy_consumed_wh, subtotal_paise, service_fee_paise, tax_paise, total_paise, issued_at
            ) VALUES (
                'QCINV-2026-' || lpad(v_i::TEXT, 5, '0'), v_pay_id, v_sess_id, v_uid, v_hpid, v_sid,
                v_energy, (v_energy * v_tariff) / 1000, 500, 0, v_gross, v_ended + INTERVAL '2 minutes'
            ) RETURNING id INTO v_inv_id;

            INSERT INTO invoice_items (invoice_id, description, quantity, unit, unit_price_paise, amount_paise) VALUES
            (v_inv_id, 'EV Charging Energy Consumed', ROUND(v_energy::NUMERIC / 1000, 3), 'kWh', v_tariff, (v_energy * v_tariff) / 1000),
            (v_inv_id, 'Platform Service Fee', 1, 'session', 500, 500);

            INSERT INTO host_earnings (host_profile_id, station_id, session_id, payment_id, energy_consumed_wh, gross_amount_paise, commission_paise, net_earning_paise, status, earned_at)
            VALUES (v_hpid, v_sid, v_sess_id, v_pay_id, v_energy, v_gross, v_comm, v_host_net,
                    CASE WHEN v_i <= 40 THEN 'SETTLED' ELSE 'PENDING_SETTLEMENT' END, v_ended)
            RETURNING id INTO v_earn_id;

            INSERT INTO financial_ledger (entry_number, account_type, direction, amount_paise, reference_type, reference_id, host_profile_id, description, recorded_at) VALUES
            ('LED-CP-' || lpad(v_i::TEXT, 5, '0'), 'CUSTOMER_PAYMENT', 'CREDIT', v_gross, 'PAYMENT', v_pay_id, v_hpid, 'Charging session payment ' || v_i, v_ended),
            ('LED-PC-' || lpad(v_i::TEXT, 5, '0'), 'PLATFORM_COMMISSION', 'CREDIT', v_comm, 'PAYMENT', v_pay_id, v_hpid, 'Platform commission 10%', v_ended),
            ('LED-HP-' || lpad(v_i::TEXT, 5, '0'), 'HOST_PAYABLE', 'CREDIT', v_host_net, 'PAYMENT', v_pay_id, v_hpid, 'Host earning payable', v_ended);

            UPDATE host_profiles SET
                total_earnings_paise = total_earnings_paise + v_host_net,
                pending_settlement_paise = pending_settlement_paise + CASE WHEN v_i > 40 THEN v_host_net ELSE 0 END,
                total_sessions_hosted = total_sessions_hosted + 1,
                total_energy_delivered_wh = total_energy_delivered_wh + v_energy
            WHERE id = v_hpid;

            UPDATE driver_profiles SET
                total_sessions = total_sessions + 1,
                total_energy_wh = total_energy_wh + v_energy,
                total_spent_paise = total_spent_paise + v_gross,
                co2_saved_grams = co2_saved_grams + ((v_energy * 700) / 1000)
            WHERE user_id = v_uid;

            -- Add reviews for first 25 sessions
            IF v_i <= 25 THEN
                INSERT INTO reviews (station_id, user_id, session_id, rating, title, comment, is_verified_session)
                VALUES (v_sid, v_uid, v_sess_id, 4 + (v_i % 2),
                        CASE WHEN v_i % 2 = 0 THEN 'Reliable and transparent billing' ELSE 'Smooth charging experience' END,
                        'Checked in easily via QR and meter readings matched my car console accurately.', TRUE);
            END IF;
        ELSIF v_i <= 90 THEN
            -- 15 upcoming confirmed bookings spaced well into the future to avoid port overlaps
            v_started := NOW() + ((v_i - 70) || ' days')::INTERVAL + INTERVAL '10 hours';
            v_ended := v_started + INTERVAL '1 hour';
            INSERT INTO bookings (
                booking_reference, driver_user_id, station_id, port_id, vehicle_id,
                start_time, end_time, status, agreed_tariff_paise_per_kwh, agreed_service_fee_paise,
                agreed_commission_bps, estimated_energy_wh, estimated_amount_paise, qr_code_token
            ) VALUES (
                'QCBK-' || lpad(v_i::TEXT, 5, '0'), v_uid, v_sid, v_pid, v_vid,
                v_started, v_ended, 'CONFIRMED', v_tariff, 500, 1000, 12000, (12 * v_tariff) + 500,
                'QR-QCBK-' || v_i || '-' || substr(md5(v_i::TEXT), 1, 8)
            );
        ELSE
            -- 10 cancelled bookings
            v_started := NOW() - ((v_i - 80) || ' days')::INTERVAL;
            v_ended := v_started + INTERVAL '1 hour';
            INSERT INTO bookings (
                booking_reference, driver_user_id, station_id, port_id, vehicle_id,
                start_time, end_time, status, agreed_tariff_paise_per_kwh, agreed_service_fee_paise,
                agreed_commission_bps, estimated_energy_wh, estimated_amount_paise, qr_code_token,
                cancelled_at, cancellation_reason
            ) VALUES (
                'QCBK-' || lpad(v_i::TEXT, 5, '0'), v_uid, v_sid, v_pid, v_vid,
                v_started, v_ended, 'CANCELLED', v_tariff, 500, 1000, 10000, (10 * v_tariff) + 500,
                'QR-QCBK-' || v_i || '-' || substr(md5(v_i::TEXT), 1, 8),
                v_started - INTERVAL '2 hours', 'Travel schedule changed'
            );
        END IF;
    END LOOP;

    -- Sample completed settlements for first 3 hosts
    FOR v_i IN 1..3 LOOP
        v_hpid := v_host_profile_ids[v_i];
        SELECT COALESCE(SUM(gross_amount_paise), 0), COALESCE(SUM(commission_paise), 0), COALESCE(SUM(net_earning_paise), 0)
        INTO v_gross, v_comm, v_host_net
        FROM host_earnings WHERE host_profile_id = v_hpid AND status = 'SETTLED';

        IF v_host_net > 0 THEN
            INSERT INTO settlements (settlement_number, host_profile_id, period_start, period_end, gross_amount_paise, commission_paise, net_payout_paise, status, payout_reference, bank_reference_masked, approved_by, approved_at, paid_at)
            VALUES ('QCSET-2026-00' || v_i, v_hpid, NOW() - INTERVAL '30 days', NOW() - INTERVAL '2 days', v_gross, v_comm, v_host_net, 'PAID', 'MOCKUTR202600' || v_i, 'XXXX-XXXX-120' || v_i, v_finance_id, NOW() - INTERVAL '1 day', NOW() - INTERVAL '1 day')
            RETURNING id INTO v_settle_id;

            INSERT INTO settlement_items (settlement_id, host_earning_id, amount_paise)
            SELECT v_settle_id, id, net_earning_paise FROM host_earnings WHERE host_profile_id = v_hpid AND status = 'SETTLED';
        END IF;
    END LOOP;

    -- 10 Pending Host Applications (5 also linked to field inspection requests)
    FOR v_i IN 1..10 LOOP
        INSERT INTO host_applications (
            application_number, applicant_user_id, onboarding_type, status,
            applicant_name, mobile_number, email, host_type, business_name, business_category,
            property_details, location_details, electricity_details, equipment_details, business_config, settlement_config,
            declaration_accepted, submitted_at
        ) VALUES (
            'QCAPP-2026-' || lpad(v_i::TEXT, 4, '0'),
            v_driver_ids[10 + v_i],
            CASE WHEN v_i % 2 = 0 THEN 'REQUEST_INSTALLATION' ELSE 'EXISTING_EQUIPMENT' END,
            CASE WHEN v_i <= 5 THEN 'FIELD_VERIFICATION_PENDING' WHEN v_i <= 8 THEN 'DOCUMENT_REVIEW' ELSE 'SUBMITTED' END,
            v_first_names[v_i] || ' ' || v_last_names[v_i],
            '+9198230' || lpad(v_i::TEXT, 5, '0'),
            'applicant' || v_i || '@demo.quickcharge.in',
            CASE WHEN v_i % 2 = 0 THEN 'BUSINESS' ELSE 'INDIVIDUAL' END,
            CASE WHEN v_i % 2 = 0 THEN v_areas[v_i] || ' Highway Hospitality' ELSE 'Private Parking ' || v_areas[v_i] END,
            CASE WHEN v_i % 3 = 0 THEN 'KIRANA_STORE' WHEN v_i % 2 = 0 THEN 'HIGHWAY_RESTAURANT' ELSE 'INDIVIDUAL' END,
            jsonb_build_object('parkingSpaces', 2 + (v_i % 4), 'propertyType', 'COMMERCIAL', 'accessType', 'PUBLIC'),
            jsonb_build_object('address', 'Survey ' || (100+v_i) || ', ' || v_areas[v_i], 'city', v_cities[v_i], 'district', 'Pune', 'state', 'Maharashtra', 'pinCode', '4110' || lpad((10+v_i)::TEXT, 2, '0'), 'latitude', v_lats[v_i], 'longitude', v_lngs[v_i]),
            jsonb_build_object('provider', 'MSEDCL', 'sanctionedLoadKw', 15 + v_i, 'availableCapacityKw', 10 + v_i, 'hasSolar', v_i % 2 = 0),
            jsonb_build_object('manufacturer', 'QuickCharge Systems', 'model', 'QC-AC22', 'ratedPowerKw', 22, 'connectorType', 'TYPE_2_AC', 'ports', 2),
            jsonb_build_object('proposedTariffInr', 14.5, 'open24x7', TRUE, 'parkingFeeInr', 0),
            jsonb_build_object('accountHolder', v_first_names[v_i] || ' ' || v_last_names[v_i], 'maskedAccount', 'XXXX-45' || lpad(v_i::TEXT, 2, '0'), 'upi', 'hostapp' || v_i || '@upi'),
            TRUE,
            NOW() - ((v_i * 2) || ' days')::INTERVAL
        ) RETURNING id INTO v_app_id;

        INSERT INTO host_application_history (application_id, from_status, to_status, changed_by, remarks)
        VALUES (v_app_id, 'DRAFT', 'SUBMITTED', v_driver_ids[10 + v_i], 'Initial host application submitted for review');

        IF v_i <= 5 THEN
            INSERT INTO verification_requests (request_number, application_id, request_type, priority, status, scheduled_at, notes)
            VALUES ('QCVR-2026-' || lpad(v_i::TEXT, 3, '0'), v_app_id, 'FIELD_VERIFICATION',
                    CASE WHEN v_i = 1 THEN 'HIGH' ELSE 'NORMAL' END, 'ASSIGNED',
                    NOW() + (v_i || ' days')::INTERVAL, 'Verify GPS coordinates, parking clearance, earthing, and MSEDCL meter capacity.')
            RETURNING id INTO v_vr_id;

            INSERT INTO verification_assignments (verification_request_id, assignee_user_id, assigned_by)
            VALUES (v_vr_id, v_verifier_id, v_admin_id);
        END IF;
    END LOOP;

    -- 5 Support Tickets
    FOR v_i IN 1..5 LOOP
        INSERT INTO support_tickets (ticket_number, user_id, station_id, assigned_to, category, priority, subject, description, status)
        VALUES (
            'QCTKT-2026-' || lpad(v_i::TEXT, 3, '0'),
            v_driver_ids[v_i],
            v_station_ids[v_i],
            v_support_id,
            CASE v_i WHEN 1 THEN 'CHARGING' WHEN 2 THEN 'BILLING' WHEN 3 THEN 'BOOKING' WHEN 4 THEN 'HOST_ONBOARDING' ELSE 'APP' END,
            CASE WHEN v_i <= 2 THEN 'HIGH' ELSE 'MEDIUM' END,
            CASE v_i
                WHEN 1 THEN 'Connector latch took two attempts at Hinjawadi'
                WHEN 2 THEN 'Clarification on parking fee in invoice'
                WHEN 3 THEN 'Need to update vehicle registration number'
                WHEN 4 THEN 'Question about MSEDCL load extension requirement'
                ELSE 'Offline station list sync timestamp inquiry'
            END,
            'Submitted by customer via QuickCharge portal for prompt support follow-up.',
            CASE WHEN v_i = 5 THEN 'RESOLVED' WHEN v_i = 4 THEN 'IN_PROGRESS' ELSE 'OPEN' END
        );
    END LOOP;

    -- 3 Disputed Transactions
    FOR v_i IN 1..3 LOOP
        SELECT id, user_id, station_id, session_id, gross_amount_paise
        INTO v_pay_id, v_uid, v_sid, v_sess_id, v_gross
        FROM payments ORDER BY created_at OFFSET v_i LIMIT 1;

        INSERT INTO disputes (dispute_number, raised_by, station_id, session_id, payment_id, dispute_type, amount_disputed_paise, description, status)
        VALUES (
            'QCDISP-2026-00' || v_i, v_uid, v_sid, v_sess_id, v_pay_id,
            CASE v_i WHEN 1 THEN 'METER_READING' WHEN 2 THEN 'CHARGER_FAILURE' ELSE 'BILLING_DISCREPANCY' END,
            ROUND(v_gross * 0.25),
            'Customer requested manual verification of meter reading delta and session billing summary.',
            CASE WHEN v_i = 3 THEN 'UNDER_REVIEW' ELSE 'OPEN' END
        );
    END LOOP;

    -- Anomaly alerts for manual review (never labeled proven fraud)
    INSERT INTO anomaly_alerts (alert_code, alert_type, severity, status, station_id, device_id, description, evidence) VALUES
    ('QCANOM-001', 'OFFLINE_SYNC_CONFLICT', 'MEDIUM', 'OPEN_REVIEW', v_station_ids[34], v_device_ids[34],
     'Delayed offline telemetry batch received after 42-minute rural network drop; requires sequence review.',
     '{"bufferedEvents": 6, "gapSeconds": 2520}'::jsonb),
    ('QCANOM-002', 'DURATION_MISMATCH', 'LOW', 'OPEN_REVIEW', v_station_ids[12], v_device_ids[12],
     'Session duration exceeded slot booking end time by 18 minutes due to slow trickle finish.',
     '{"overrunMinutes": 18}'::jsonb);

    -- Initial notifications & audit logs
    INSERT INTO notifications (user_id, title, message, type, channel) VALUES
    (v_demo_driver_id, 'Welcome to QuickCharge Pune', 'Your vehicle Tata Nexon.ev is configured. Explore 40+ charging locations across Pune & highways.', 'SYSTEM', 'IN_APP'),
    (v_demo_host_id, 'Weekly Settlement Credited', 'Mock payout QCSET-2026-001 has been processed to your verified bank reference.', 'SETTLEMENT', 'IN_APP'),
    (v_admin_id, '10 Host Applications Pending', '5 applications are awaiting field verification and 3 are in document review.', 'OPERATIONS', 'IN_APP');

    INSERT INTO audit_logs (actor_user_id, actor_email, actor_role, action, module, entity_type, summary) VALUES
    (v_super_admin_id, 'superadmin@quickcharge.in', 'SUPER_ADMIN', 'SEED_INITIALIZED', 'system', 'DATABASE', 'Initialized QuickCharge Pune development dataset');

END $$;

-- Existing demo records are reused without changing their data.
INSERT INTO users (
    id, name, email, password, phone, language
) VALUES
    ('ce644917-2810-58dc-bb37-c5d765d2b13d', 'Водитель 1', 'driver1@demo.test', '$2a$10$Uhgg16Rvs4cL0eD7b2Iv7ebKNuaNbuOWi/yXHd1xw7yMaz9ElUfXm', '+996000000001', 'ru'),
    ('ff257abe-945f-59c9-ad46-a689176ba186', 'Водитель 2', 'driver2@demo.test', '$2a$10$Uhgg16Rvs4cL0eD7b2Iv7ebKNuaNbuOWi/yXHd1xw7yMaz9ElUfXm', '+996000000002', 'ru'),
    ('e4cc9edc-35f6-5b88-98f0-9f16dde02131', 'Клиент 1', 'client1@demo.test', '$2a$10$Uhgg16Rvs4cL0eD7b2Iv7ebKNuaNbuOWi/yXHd1xw7yMaz9ElUfXm', '+996000000003', 'ru'),
    ('53425d57-9144-53ca-82e0-13b81977404a', 'Клиент 2', 'client2@demo.test', '$2a$10$Uhgg16Rvs4cL0eD7b2Iv7ebKNuaNbuOWi/yXHd1xw7yMaz9ElUfXm', '+996000000004', 'ru')
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM users u CROSS JOIN roles r
WHERE u.id IN ('ce644917-2810-58dc-bb37-c5d765d2b13d', 'ff257abe-945f-59c9-ad46-a689176ba186', 'e4cc9edc-35f6-5b88-98f0-9f16dde02131', '53425d57-9144-53ca-82e0-13b81977404a')
  AND (r.role_name = 'CLIENT' OR (r.role_name = 'DRIVER' AND u.id IN ('ce644917-2810-58dc-bb37-c5d765d2b13d', 'ff257abe-945f-59c9-ad46-a689176ba186')))
ON CONFLICT (user_id, role_id) DO NOTHING;

INSERT INTO vehicles (
    id, owner_id, vehicle_type, brand, model, license_plate, color, passenger_capacity, load_capacity_kg, body_type
) VALUES
    ('c30c5640-2a82-55f1-88ca-dd6d7daf3fab', 'ce644917-2810-58dc-bb37-c5d765d2b13d', 'CAR', 'Toyota', 'Camry', '01777SGA', 'Белый', 4, NULL, NULL),
    ('bd780f3f-a575-5cb7-b393-cf1e1a0810db', 'ff257abe-945f-59c9-ad46-a689176ba186', 'PORTER', 'Hyundai', 'Porter', '01888SGB', 'Синий', 2, 1000, 'CLOSED')
ON CONFLICT (id) DO NOTHING;

INSERT INTO trips (
    id, driver_id, vehicle_id, from_label, from_latitude, from_longitude, from_locality_key, from_locality_name, to_label, to_latitude, to_longitude, to_locality_key, to_locality_name, departure_at, offered_seats, allows_parcels, allows_baggage, comment, price_per_passenger, status
) VALUES
    ('ef6630bb-4f67-5f32-a1e5-3a76a5f0ebcc', 'ce644917-2810-58dc-bb37-c5d765d2b13d', 'c30c5640-2a82-55f1-88ca-dd6d7daf3fab', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', 'Чолпон-Ата', 42.6496, 77.0821, 'kg:cholpon-ata', 'Чолпон-Ата', ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 7 + TIME '09:00:00') AT TIME ZONE 'Asia/Bishkek', 3, TRUE, TRUE, 'Есть место для чемоданов. По дороге остановимся на обед.', 700, 'PUBLISHED'),
    ('a4688b86-186e-5d79-8a2d-c6d153017bea', 'ce644917-2810-58dc-bb37-c5d765d2b13d', 'c30c5640-2a82-55f1-88ca-dd6d7daf3fab', 'Ош', 40.5283, 72.7985, 'kg:osh', 'Ош', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 14 + TIME '07:00:00') AT TIME ZONE 'Asia/Bishkek', 4, FALSE, TRUE, 'Комфортная поездка с остановками по пути.', 1800, 'PUBLISHED'),
    ('a5de4d25-3b67-5e98-868b-d72ea4cd3f69', 'ff257abe-945f-59c9-ad46-a689176ba186', 'bd780f3f-a575-5cb7-b393-cf1e1a0810db', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', 'Каракол', 42.4907, 78.3936, 'kg:karakol', 'Каракол', ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 21 + TIME '10:00:00') AT TIME ZONE 'Asia/Bishkek', 0, TRUE, FALSE, 'Возьму коробки и небольшие посылки. Закрытый кузов.', NULL, 'PUBLISHED')
ON CONFLICT (id) DO NOTHING;

INSERT INTO cargo_requests (
    id, client_id, from_label, from_latitude, from_longitude, from_locality_key, from_locality_name, to_label, to_latitude, to_longitude, to_locality_key, to_locality_name, departure_at, cargo_type, vehicle_type, weight_kg, dimensions, budget, comment, status
) VALUES
    ('c57ec37d-ec0e-52c8-8b3f-3ecd75c35914', 'e4cc9edc-35f6-5b88-98f0-9f16dde02131', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', 'Токмок', 42.8421, 75.3015, 'kg:tokmok', 'Токмок', ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 7 + TIME '12:00:00') AT TIME ZONE 'Asia/Bishkek', 'Мебель', 'PORTER', 250, 'Диван 200 × 90 × 80 см и 6 коробок', 3000, 'Нужен закрытый кузов. Помогу с погрузкой.', 'OPEN'),
    ('caa86e97-0d3d-5c7f-844e-2412fd6d6564', '53425d57-9144-53ca-82e0-13b81977404a', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', 'Каракол', 42.4907, 78.3936, 'kg:karakol', 'Каракол', ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 14 + TIME '10:00:00') AT TIME ZONE 'Asia/Bishkek', 'Строительные материалы', 'PORTER', 800, '40 мешков по 20 кг', 12000, 'Погрузка со склада, разгрузка во дворе.', 'OPEN')
ON CONFLICT (id) DO NOTHING;

INSERT INTO parcel_orders (
    id, sender_id, from_label, from_latitude, from_longitude, from_locality_key, from_locality_name, to_label, to_latitude, to_longitude, to_locality_key, to_locality_name, category, description, weight_kg, dimensions, delivery_date, budget, status
) VALUES
    ('dfcbc8cd-b77e-5306-840f-f758cc9166ab', 'e4cc9edc-35f6-5b88-98f0-9f16dde02131', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', 'Чолпон-Ата', 42.6496, 77.0821, 'kg:cholpon-ata', 'Чолпон-Ата', 'DOCUMENTS', 'Папка с документами в запечатанном конверте.', 0.3, 'Конверт A4', (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 7, 300, 'OPEN'),
    ('2ea36a5e-7998-5fda-823a-253db3b23511', '53425d57-9144-53ca-82e0-13b81977404a', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', 'Каракол', 42.4907, 78.3936, 'kg:karakol', 'Каракол', 'CLOTHES', 'Коробка с зимней одеждой.', 5, '40 × 30 × 30 см', (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 21, 600, 'OPEN')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ride_requests (
    id, passenger_id, from_label, from_latitude, from_longitude, from_locality_key, from_locality_name, to_label, to_latitude, to_longitude, to_locality_key, to_locality_name, departure_at, passengers, baggage, desired_price, comment, contact_method, status
) VALUES
    ('836e5db0-0ebf-5703-b17e-42fdf951e533', 'e4cc9edc-35f6-5b88-98f0-9f16dde02131', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', 'Чолпон-Ата', 42.6496, 77.0821, 'kg:cholpon-ata', 'Чолпон-Ата', ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 7 + TIME '09:00:00') AT TIME ZONE 'Asia/Bishkek', 1, TRUE, 700, 'Один пассажир и небольшой чемодан.', 'CALL', 'OPEN'),
    ('63b5b13f-b221-5a35-b072-c35ffd62af73', '53425d57-9144-53ca-82e0-13b81977404a', 'Ош', 40.5283, 72.7985, 'kg:osh', 'Ош', 'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек', ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 14 + TIME '07:00:00') AT TIME ZONE 'Asia/Bishkek', 2, FALSE, 1800, 'Ищем два места. Время выезда можно обсудить.', 'WHATSAPP', 'OPEN')
ON CONFLICT (id) DO NOTHING;

INSERT INTO passenger_requests (
    id, trip_id, passenger_id, agreed_price, status
) VALUES
    ('9a53207c-100e-5684-9643-d84ca34114fb', 'ef6630bb-4f67-5f32-a1e5-3a76a5f0ebcc', 'e4cc9edc-35f6-5b88-98f0-9f16dde02131', 700, 'PENDING')
ON CONFLICT (id) DO NOTHING;

INSERT INTO parcel_requests (
    id, trip_id, sender_id, description, price, status
) VALUES
    ('b3893085-6573-51d3-a45c-3098a7fa77fa', 'a5de4d25-3b67-5e98-868b-d72ea4cd3f69', '53425d57-9144-53ca-82e0-13b81977404a', 'Коробка с зимней одеждой, 5 кг.', NULL, 'WAITING_PRICE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO cargo_offers (
    id, cargo_request_id, vehicle_id, price, comment, status
) VALUES
    ('14d60d2f-95cd-5bbc-b0be-9184822632c2', 'c57ec37d-ec0e-52c8-8b3f-3ecd75c35914', 'bd780f3f-a575-5cb7-b393-cf1e1a0810db', 2800, 'Могу забрать к полудню. Помогу загрузить коробки.', 'PENDING')
ON CONFLICT (id) DO NOTHING;

INSERT INTO free_transports (
    id, driver_id, vehicle_id, mode,
    from_label, from_latitude, from_longitude, from_locality_key, from_locality_name,
    to_label, to_latitude, to_longitude, to_locality_key, to_locality_name,
    available_from, available_until, conditions, price_unit, price, status
) VALUES (
    'd3e74540-2a4f-524b-8f27-66f7feb2db29',
    'ce644917-2810-58dc-bb37-c5d765d2b13d', 'c30c5640-2a82-55f1-88ca-dd6d7daf3fab', 'ROUTE',
    'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек',
    'Чолпон-Ата', 42.6496, 77.0821, 'kg:cholpon-ata', 'Чолпон-Ата',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + TIME '09:00') AT TIME ZONE 'Asia/Bishkek',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 7 + TIME '20:00') AT TIME ZONE 'Asia/Bishkek',
    'Возьму документы, небольшие коробки или чемоданы. Время выезда согласуем по телефону.',
    'PER_TRIP', 2500, 'OPEN'
)
ON CONFLICT (id) DO NOTHING;

INSERT INTO free_transports (
    id, driver_id, vehicle_id, mode,
    area_label, area_latitude, area_longitude, area_locality_key, area_locality_name,
    available_from, available_until, conditions, price_unit, price, status
) VALUES
    (
        '21acae20-c344-548d-a4c2-35fceb8d7b42',
        'ff257abe-945f-59c9-ad46-a689176ba186', 'bd780f3f-a575-5cb7-b393-cf1e1a0810db', 'AREA',
        'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек',
        ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + TIME '09:00') AT TIME ZONE 'Asia/Bishkek',
        ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 7 + TIME '20:00') AT TIME ZONE 'Asia/Bishkek',
        'Перевезу мебель и бытовую технику по городу. Закрытый кузов, есть ремни для крепления.',
        'PER_HOUR', 800, 'OPEN'
    ),
    (
        '40899b3e-e10d-5f3e-9fbb-8e67d8fcb660',
        'ff257abe-945f-59c9-ad46-a689176ba186', 'bd780f3f-a575-5cb7-b393-cf1e1a0810db', 'AREA',
        'Токмок', 42.8421, 75.3015, 'kg:tokmok', 'Токмок',
        ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + TIME '09:00') AT TIME ZONE 'Asia/Bishkek',
        ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 7 + TIME '20:00') AT TIME ZONE 'Asia/Bishkek',
        'Помогу с переездом или доставкой покупок. Стоимость зависит от груза и адресов.',
        'NEGOTIABLE', NULL, 'OPEN'
    )
ON CONFLICT (id) DO NOTHING;

INSERT INTO free_transports (
    id, driver_id, vehicle_id, mode,
    from_label, from_latitude, from_longitude, from_locality_key, from_locality_name,
    to_label, to_latitude, to_longitude, to_locality_key, to_locality_name,
    available_from, available_until, conditions, price_unit, price, status
) VALUES (
    '66be4358-982c-5e5f-bd50-ed09287438ac',
    'ff257abe-945f-59c9-ad46-a689176ba186', 'bd780f3f-a575-5cb7-b393-cf1e1a0810db', 'ROUTE',
    'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек',
    'Токмок', 42.8421, 75.3015, 'kg:tokmok', 'Токмок',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + TIME '09:00') AT TIME ZONE 'Asia/Bishkek',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 7 + TIME '20:00') AT TIME ZONE 'Asia/Bishkek',
    'Перевозка мебели в закрытом кузове. Помогу с погрузкой.', 'PER_TRIP', 2800, 'BOOKED'
)
ON CONFLICT (id) DO NOTHING;

INSERT INTO free_transports (
    id, driver_id, vehicle_id, mode,
    from_label, from_latitude, from_longitude, from_locality_key, from_locality_name,
    to_label, to_latitude, to_longitude, to_locality_key, to_locality_name,
    available_from, available_until, conditions, price_unit, price, status, created_at, updated_at
) VALUES (
    '3d05092a-b0b4-58d6-8a69-df89b09354c2',
    'ce644917-2810-58dc-bb37-c5d765d2b13d', 'c30c5640-2a82-55f1-88ca-dd6d7daf3fab', 'ROUTE',
    'Бишкек', 42.8746, 74.5698, 'kg:bishkek', 'Бишкек',
    'Кант', 42.8911, 74.8508, 'kg:kant', 'Кант',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date - 1 + TIME '08:00') AT TIME ZONE 'Asia/Bishkek',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date - 1 + TIME '18:00') AT TIME ZONE 'Asia/Bishkek',
    'Доставка небольших посылок и документов.', 'PER_TRIP', 1200, 'COMPLETED',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date - 2 + TIME '09:00') AT TIME ZONE 'Asia/Bishkek',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date - 1 + TIME '17:00') AT TIME ZONE 'Asia/Bishkek'
)
ON CONFLICT (id) DO NOTHING;

INSERT INTO free_transport_requests (
    id, free_transport_id, client_id, requested_date, description, comment, status
) VALUES
    (
        'd90b0520-1389-5bb6-8976-b9e165064c9c', 'd3e74540-2a4f-524b-8f27-66f7feb2db29',
        'e4cc9edc-35f6-5b88-98f0-9f16dde02131',
        (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 1,
        'Две коробки с одеждой, общий вес около 12 кг.', 'Забрать возле Западного автовокзала.', 'PENDING'
    ),
    (
        'e6307c13-8db6-51e8-b821-2e525e77a0a9', 'd3e74540-2a4f-524b-8f27-66f7feb2db29',
        '53425d57-9144-53ca-82e0-13b81977404a',
        (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 1,
        'Чемодан и пакет с детскими вещами.', 'Получатель встретит при въезде в город.', 'PENDING'
    ),
    (
        '6bd48276-4243-5a59-a01d-6ad63328a419', '66be4358-982c-5e5f-bd50-ed09287438ac',
        'e4cc9edc-35f6-5b88-98f0-9f16dde02131',
        (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 1,
        'Диван и шесть коробок с вещами.', 'На погрузке и разгрузке помогу.', 'ACCEPTED'
    ),
    (
        '87a7e0d6-b281-5054-98aa-e937bd425760', '66be4358-982c-5e5f-bd50-ed09287438ac',
        '53425d57-9144-53ca-82e0-13b81977404a',
        (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date + 1,
        'Два письменных стола и четыре стула.', NULL, 'CLOSED'
    )
ON CONFLICT (id) DO NOTHING;

INSERT INTO free_transport_requests (
    id, free_transport_id, client_id, requested_date, description, comment, status, created_at, updated_at
) VALUES (
    '5f31be90-cb5e-5f80-94ea-82aef2f17313', '3d05092a-b0b4-58d6-8a69-df89b09354c2',
    '53425d57-9144-53ca-82e0-13b81977404a',
    (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date - 1,
    'Папка с документами в запечатанном конверте.', 'Передать получателю лично.', 'COMPLETED',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date - 2 + TIME '10:00') AT TIME ZONE 'Asia/Bishkek',
    ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Bishkek')::date - 1 + TIME '17:00') AT TIME ZONE 'Asia/Bishkek'
)
ON CONFLICT (id) DO NOTHING;

-- Chat messages and reviews of the #332 demo data were taken from one shared list,
-- so a passenger chat could talk about parcels and a trip review about cargo.
-- Rewrite them so the text fits the order type and who is writing.

WITH demo_conv AS (
    SELECT c.id, c.order_type, c.customer_id, abs(hashtext(c.id::text)) % 3 AS v
    FROM chat_conversations c
    JOIN users u ON u.id = c.customer_id
    WHERE lower(u.email) ~ '\.(c|d)[0-9]{2}@demo\.test$'
), numbered AS (
    SELECT m.id, d.order_type, d.v, m.sender_id = d.customer_id AS from_customer,
           row_number() OVER (PARTITION BY m.conversation_id, m.sender_id = d.customer_id
                              ORDER BY m.created_at, m.id) AS k
    FROM chat_messages m
    JOIN demo_conv d ON d.id = m.conversation_id
    WHERE NOT m.automatic
), texts AS (
    SELECT n.id,
        CASE
            WHEN n.order_type = 'RIDE' AND n.v <> 1 AND n.from_customer THEN (ARRAY[
                'Здравствуйте! Заберёте прямо от дома?',
                'Отлично. Багаж небольшой, один чемодан.',
                'Можно выехать на 15 минут позже?'])[n.k]
            WHEN n.order_type = 'RIDE' AND n.v <> 1 THEN (ARRAY[
                'Да, подъеду по адресу из заявки и позвоню за 10 минут.',
                'Хорошо, места хватит.',
                'Да, подожду.'])[n.k]
            WHEN n.order_type = 'RIDE' AND n.from_customer THEN (ARRAY[
                'Добрый день! Детское кресло есть?',
                'Тогда возьму своё, спасибо.',
                'Буду готов к выезду, позвоните, как подъедете.'])[n.k]
            WHEN n.order_type = 'RIDE' THEN (ARRAY[
                'Нет, своего кресла нет.',
                'Хорошо, места хватит.',
                'Договорились, позвоню.'])[n.k]
            WHEN n.v = 0 AND n.from_customer THEN (ARRAY[
                'Здравствуйте! Где удобно встретиться?',
                'Хорошо. У меня одна сумка и рюкзак, поместится?',
                'Буду за 10 минут до выезда.'])[n.k]
            WHEN n.v = 0 THEN (ARRAY[
                'Давайте у автовокзала, у главного входа.',
                'Да, багажник свободный.',
                'Договорились, до встречи!'])[n.k]
            WHEN n.v = 1 AND n.from_customer THEN (ARRAY[
                'Добрый день! Во сколько лучше подойти?',
                'Можно немного задержаться, минут на 5?',
                'Спасибо!'])[n.k]
            WHEN n.v = 1 THEN (ARRAY[
                'Подходите за 10 минут до выезда, я уже буду на месте.',
                'Да, подожду, только предупредите.',
                'Не за что, до встречи!'])[n.k]
            WHEN n.from_customer THEN (ARRAY[
                'Саламатсызбы! Кайда жолугабыз?',
                'Макул. Жүгүм бир гана сумка.',
                'Он мүнөт эрте келем.'])[n.k]
            ELSE (ARRAY[
                'Автовокзалдын жанында жолугалы.',
                'Болот, орун жетиштүү.',
                'Макул, көрүшкөнчө!'])[n.k]
        END AS body
    FROM numbered n
    WHERE n.order_type IN ('PASSENGER', 'RIDE')
)
UPDATE chat_messages m
SET body = t.body
FROM texts t
WHERE t.id = m.id AND t.body IS NOT NULL;

WITH demo_reviews AS (
    SELECT r.id, r.rating, abs(hashtext(r.id::text)) % 3 + 1 AS v,
        CASE
            WHEN r.passenger_request_id IS NOT NULL OR r.ride_request_id IS NOT NULL THEN 'trip'
            WHEN r.parcel_request_id IS NOT NULL OR r.parcel_order_id IS NOT NULL THEN 'parcel'
            ELSE 'cargo'
        END AS kind
    FROM reviews r
    JOIN users u ON u.id = r.author_id
    WHERE lower(u.email) ~ '\.(c|d)[0-9]{2}@demo\.test$'
), texts AS (
    SELECT d.id,
        CASE
            WHEN d.rating <= 2 THEN 'Опоздали на час, не предупредили.'
            WHEN d.kind = 'trip' AND d.rating = 5 THEN (ARRAY[
                'Всё отлично, вовремя и аккуратно.', 'Вежливый водитель, рекомендую.', 'Баары жакшы, рахмат!'])[d.v]
            WHEN d.kind = 'trip' AND d.rating = 4 THEN 'Хорошая поездка, немного задержались.'
            WHEN d.kind = 'trip' THEN 'Нормально, но долго ждали на старте.'
            WHEN d.kind = 'parcel' AND d.rating = 5 THEN (ARRAY[
                'Посылку доставили вовремя, спасибо.', 'Всё отлично, получатель доволен.', 'Баары жакшы, рахмат!'])[d.v]
            WHEN d.kind = 'parcel' AND d.rating = 4 THEN 'Посылку доставили целой, но чуть позже.'
            WHEN d.kind = 'parcel' THEN 'Нормально, но долго ждали водителя.'
            WHEN d.rating = 5 THEN (ARRAY[
                'Помогли с погрузкой, спасибо.', 'Всё отлично, вовремя и аккуратно.', 'Вежливый водитель, рекомендую.'])[d.v]
            WHEN d.rating = 4 THEN 'Груз доставили целым, немного задержались.'
            ELSE 'Нормально, но долго ждали машину.'
        END AS text
    FROM demo_reviews d
)
UPDATE reviews r
SET text = t.text
FROM texts t
WHERE t.id = r.id;

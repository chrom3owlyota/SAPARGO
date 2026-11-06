update passenger_requests set status = 'CONFIRMED', trip_id = 'a5de4d25-3b67-5e98-868b-d72ea4cd3f69'
where id = '9a53207c-100e-5684-9643-d84ca34114fb';

update parcel_requests set status = 'CONFIRMED', price = 200
where id = 'b3893085-6573-51d3-a45c-3098a7fa77fa';

update cargo_requests set request_type = 'ANIMALS', cargo_type = null, weight_kg = null, dimensions = null,
    animal_type = 'OTHER', animal_count = 1, status = 'DRIVER_SELECTED'
where id = 'caa86e97-0d3d-5c7f-844e-2412fd6d6564';

insert into cargo_offers (cargo_request_id, vehicle_id, price, status)
values ('caa86e97-0d3d-5c7f-844e-2412fd6d6564', 'bd780f3f-a575-5cb7-b393-cf1e1a0810db', 900, 'ACCEPTED');

update cargo_requests set status = 'DRIVER_SELECTED' where id = 'c57ec37d-ec0e-52c8-8b3f-3ecd75c35914';
update cargo_offers set status = 'ACCEPTED' where id = '14d60d2f-95cd-5bbc-b0be-9184822632c2';

insert into parcel_offers (parcel_order_id, vehicle_id, price, pickup_at, status)
values ('dfcbc8cd-b77e-5306-840f-f758cc9166ab', 'bd780f3f-a575-5cb7-b393-cf1e1a0810db', 200, now(), 'ACCEPTED');
update parcel_orders set status = 'DRIVER_SELECTED' where id = 'dfcbc8cd-b77e-5306-840f-f758cc9166ab';

insert into ride_offers (ride_request_id, driver_id, price, status)
values ('836e5db0-0ebf-5703-b17e-42fdf951e533', 'ff257abe-945f-59c9-ad46-a689176ba186', 700, 'ACCEPTED');
update ride_requests set status = 'DRIVER_SELECTED' where id = '836e5db0-0ebf-5703-b17e-42fdf951e533';

insert into user_restrictions (user_id, created_by_id, type, reason)
values ('ff257abe-945f-59c9-ad46-a689176ba186', '53425d57-9144-53ca-82e0-13b81977404a', 'ACTIONS', 'Проверка');

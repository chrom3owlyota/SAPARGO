-- One-time avatars for accounts already present in the demo database.
-- Existing uploaded photographs are preserved.
with avatar_sizes(variant, size_bytes) as (
    values (0, 44392), (1, 49365), (2, 46244), (3, 54658), (4, 54314)
), accounts as (
    select u.id,
           md5('sapargo-demo-avatar-v1:' || u.id::text)::uuid as photo_id,
           case lower(u.email)
               when 'admin@demo.test' then 0
               when 'driver1@demo.test' then 1
               when 'driver2@demo.test' then 2
               when 'client1@demo.test' then 3
               when 'client2@demo.test' then 4
               else ascii(left(u.id::text, 1)) % 5
           end as variant
    from users u
    where not exists (select 1 from photos p where p.profile_owner_id = u.id)
)
insert into photos(id, profile_owner_id, storage_key, content_type, size_bytes)
select a.photo_id, a.id, a.photo_id::text || '.jpg', 'image/jpeg', s.size_bytes
from accounts a join avatar_sizes s on s.variant = a.variant
on conflict do nothing;

begin;

create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;
select plan(14);

-- Check bucket metadata and the table that enforces object permissions.
select ok(
    exists (
        select 1
        from storage.buckets
        where id = 'attachments'
            and name = 'attachments'
            and not public
            and file_size_limit = 50000000
            and allowed_mime_types = array['application/octet-stream']::text[]
    ),
    'attachments bucket is private and accepts only opaque uploads up to 50 MB'
);

select ok(
    (select relrowsecurity from pg_class where oid = 'storage.objects'::regclass),
    'Storage object RLS is enabled'
);

-- Alice and Bob share the conversation. Carol has an account but is outside it.
insert into auth.users (id, email) values
    ('71000000-0000-4000-8000-000000000001', 'attach-alice@example.invalid'),
    ('71000000-0000-4000-8000-000000000002', 'attach-bob@example.invalid'),
    ('71000000-0000-4000-8000-000000000003', 'attach-carol@example.invalid');

insert into public.profiles (id, username, display_name) values
    ('71000000-0000-4000-8000-000000000001', 'tap_attach_alice', 'Alice'),
    ('71000000-0000-4000-8000-000000000002', 'tap_attach_bob', 'Bob'),
    ('71000000-0000-4000-8000-000000000003', 'tap_attach_carol', 'Carol');

insert into public.conversations (id, type, direct_key, created_by) values (
    '72000000-0000-4000-8000-000000000001',
    'direct',
    '71000000-0000-4000-8000-000000000001:71000000-0000-4000-8000-000000000002',
    '71000000-0000-4000-8000-000000000001'
);

insert into public.conversation_members (conversation_id, user_id, role) values
    ('72000000-0000-4000-8000-000000000001', '71000000-0000-4000-8000-000000000001', 'admin'),
    ('72000000-0000-4000-8000-000000000001', '71000000-0000-4000-8000-000000000002', 'member');

-- Emulate the authenticated database requests made by the Storage API.
set local role authenticated;
set local "request.jwt.claim.sub" = '71000000-0000-4000-8000-000000000001';

select lives_ok(
    $$ insert into storage.objects (bucket_id, name) values
       ('attachments', '72000000-0000-4000-8000-000000000001/73000000-0000-4000-8000-000000000001') $$,
    'Alice can insert an object in her conversation'
);

select is(
    (select count(*) from storage.objects where bucket_id = 'attachments'),
    1::bigint,
    'Alice can read the inserted object'
);

select throws_ok(
    $$ insert into storage.objects (bucket_id, name) values
       ('attachments', 'invalid/73000000-0000-4000-8000-000000000002') $$,
    '42501', null,
    'A non-UUID prefix is rejected by RLS without a cast error'
);

select throws_ok(
    $$ insert into storage.objects (bucket_id, name) values
       ('attachments', '72000000-0000-4000-8000-000000000001/photo.jpg') $$,
    '42501', null,
    'The object name must be an opaque UUID'
);

select throws_ok(
    $$ insert into storage.objects (bucket_id, name) values
       ('attachments', '72000000-0000-4000-8000-000000000099/73000000-0000-4000-8000-000000000002') $$,
    '42501', null,
    'A valid UUID for a conversation Alice cannot access is rejected'
);

with changed as (
    update storage.objects set metadata = '{}'::jsonb
    where bucket_id = 'attachments'
    returning 1
)
select is(
    (select count(*) from changed),
    0::bigint,
    'Alice cannot update attachment objects'
);

set local "request.jwt.claim.sub" = '71000000-0000-4000-8000-000000000002';

select is(
    (select count(*) from storage.objects where bucket_id = 'attachments'),
    1::bigint,
    'Bob can read the object in their shared conversation'
);

select lives_ok(
    $$ insert into storage.objects (bucket_id, name) values
       ('attachments', '72000000-0000-4000-8000-000000000001/73000000-0000-4000-8000-000000000002') $$,
    'Bob can also insert an object in their shared conversation'
);

set local "request.jwt.claim.sub" = '71000000-0000-4000-8000-000000000003';

select is(
    (select count(*) from storage.objects where bucket_id = 'attachments'),
    0::bigint,
    'Carol cannot read objects in the conversation'
);

select throws_ok(
    $$ insert into storage.objects (bucket_id, name) values
       ('attachments', '72000000-0000-4000-8000-000000000001/73000000-0000-4000-8000-000000000002') $$,
    '42501', null,
    'Carol cannot upload to the conversation'
);

reset role;
set local "request.jwt.claim.sub" = '';
set local role anon;

select is(
    (select count(*) from storage.objects where bucket_id = 'attachments'),
    0::bigint,
    'Anonymous requests cannot read attachments'
);

select throws_ok(
    $$ insert into storage.objects (bucket_id, name) values
       ('attachments', '72000000-0000-4000-8000-000000000001/73000000-0000-4000-8000-000000000003') $$,
    '42501', null,
    'Anonymous requests cannot upload attachments'
);

reset role;
select * from finish();
rollback;

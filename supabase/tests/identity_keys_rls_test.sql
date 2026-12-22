begin;

create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(8);

insert into auth.users (id, email) values
    ('74000000-0000-4000-8000-000000000001', 'identity-alice@example.invalid'),
    ('74000000-0000-4000-8000-000000000002', 'identity-bob@example.invalid');

insert into public.profiles (id, username) values
    ('74000000-0000-4000-8000-000000000001', 'identity_alice'),
    ('74000000-0000-4000-8000-000000000002', 'identity_bob');

select ok(
    not has_table_privilege('anon', 'public.identity_keys', 'SELECT'),
    'Anonymous clients cannot read identity keys'
);

set local role authenticated;
set local request.jwt.claim.sub = '74000000-0000-4000-8000-000000000001';

select lives_ok(
    $$insert into public.identity_keys (user_id, agreement_key, signing_key, algorithm)
      values (
          '74000000-0000-4000-8000-000000000001',
          decode(repeat('11', 32), 'hex'),
          decode(repeat('22', 32), 'hex'),
          'a1-v1'
      )$$,
    'Alice can publish her own public keys'
);

select is(
    (select count(*) from public.identity_keys), 1::bigint,
    'Alice can read her row'
);

select throws_ok(
    $$update public.identity_keys set signing_key = decode('00', 'hex')$$,
    '23514', null, 'A signing key with the wrong length is rejected'
);

set local request.jwt.claim.sub = '74000000-0000-4000-8000-000000000002';

select is(
    (select count(*) from public.identity_keys), 0::bigint,
    'Bob cannot read Alice''s row through the owner policy'
);

with changed as (
    update public.identity_keys
    set signing_key = decode(repeat('33', 32), 'hex')
    returning user_id
)
select is(
    (select count(*) from changed), 0::bigint,
    'Bob cannot replace Alice''s signing key'
);

-- A direct chat grants read access to public keys.
reset role;

insert into public.conversations (id, type, direct_key, created_by)
values (
    '74000000-0000-4000-8000-000000000010',
    'direct',
    '74000000-0000-4000-8000-000000000001:' ||
        '74000000-0000-4000-8000-000000000002',
    '74000000-0000-4000-8000-000000000001'
);

insert into public.conversation_members (conversation_id, user_id) values
    ('74000000-0000-4000-8000-000000000010', '74000000-0000-4000-8000-000000000001'),
    ('74000000-0000-4000-8000-000000000010', '74000000-0000-4000-8000-000000000002');

set local role authenticated;
set local request.jwt.claim.sub = '74000000-0000-4000-8000-000000000002';

select is(
    (select count(*) from public.identity_keys
     where user_id = '74000000-0000-4000-8000-000000000001'),
    1::bigint,
    'Bob can read Alice''s public keys after they share a direct chat'
);

with changed as (
    update public.identity_keys
    set signing_key = decode(repeat('44', 32), 'hex')
    where user_id = '74000000-0000-4000-8000-000000000001'
    returning user_id
)
select is(
    (select count(*) from changed),
    0::bigint,
    'Sharing a direct chat still gives Bob no write access to Alice''s keys'
);

select * from finish();
rollback;

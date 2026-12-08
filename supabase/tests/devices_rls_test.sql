begin;

create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(34);

insert into auth.users (id, email) values
    ('70000000-0000-4000-8000-000000000001', 'devices-alice@example.invalid'),
    ('70000000-0000-4000-8000-000000000002', 'devices-bob@example.invalid');

select has_table('public', 'devices', 'Devices table exists');

select columns_are(
    'public', 'devices',
    array['id', 'user_id', 'fcm_token', 'last_seen_at'],
    'Devices uses the four columns from the plan'
);

select has_function(
    'public', 'register_device', array['text'],
    'Registration accepts one text argument'
);

select is(
    pg_get_function_result('public.register_device(text)'::regprocedure),
    'void',
    'Registration returns no token data'
);

select ok(
    (select relrowsecurity from pg_class
     where oid = 'public.devices'::regclass),
    'RLS is enabled'
);

select ok(
    not has_table_privilege('anon', 'public.devices', 'SELECT'),
    'Anonymous callers cannot read tokens'
);

select ok(
    not has_function_privilege('anon', 'public.register_device(text)', 'EXECUTE'),
    'Anonymous callers cannot execute registration'
);

select ok(
    not has_table_privilege('authenticated', 'public.devices', 'INSERT'),
    'Clients cannot insert device rows directly'
);

select ok(
    not has_table_privilege('authenticated', 'public.devices', 'UPDATE'),
    'Clients cannot update device rows directly'
);

set local role authenticated;
set local request.jwt.claim.sub = '';

select throws_ok(
    $$select public.register_device('token-without-owner')$$,
    '42501', null, 'Missing caller identity is rejected'
);

set local request.jwt.claim.sub = '70000000-0000-4000-8000-000000000001';

select throws_ok(
    $$select public.register_device(null)$$,
    '22023', null, 'Null token is rejected'
);

select throws_ok(
    $$select public.register_device('')$$,
    '22023', null, 'Empty token is rejected'
);

select throws_ok(
    $$select public.register_device('   ')$$,
    '22023', null, 'Blank token is rejected'
);

select throws_ok(
    $$select public.register_device(repeat('x', 4097))$$,
    '22023', null, 'Oversized token is rejected'
);

select lives_ok(
    $$select public.register_device('token-alice-v1')$$,
    'Alice registers her first token'
);

select results_eq(
    $$select fcm_token from public.devices$$,
    array['token-alice-v1'::text],
    'Alice reads exactly her registration'
);

reset role;
update public.devices
set id = '71000000-0000-4000-8000-000000000001',
    last_seen_at = '2000-01-01T00:00:00Z'
where user_id = '70000000-0000-4000-8000-000000000001';

set local role authenticated;

select lives_ok(
    $$select public.register_device('token-alice-v1')$$,
    'Registering the same token again succeeds'
);

select is(
    (select count(*) from public.devices), 1::bigint,
    'Repeated registration does not create another row'
);

select ok(
    (select last_seen_at > '2000-01-01T00:00:00Z'::timestamptz
     from public.devices),
    'Registration refreshes the server timestamp'
);

select is(
    (select id from public.devices),
    '71000000-0000-4000-8000-000000000001'::uuid,
    'Repeated registration preserves the row ID'
);

select lives_ok(
    $$select public.register_device('token-alice-v2')$$,
    'Alice registers a refreshed token'
);

select results_eq(
    $$select fcm_token from public.devices$$,
    array['token-alice-v2'::text],
    'Token refresh replaces the previous token'
);

set local request.jwt.claim.sub = '70000000-0000-4000-8000-000000000002';

select is_empty(
    $$select * from public.devices$$,
    'Bob cannot read Alice device'
);

select lives_ok(
    $$select public.register_device('token-bob-v1')$$,
    'Bob registers his own token'
);

select throws_ok(
    $$update public.devices set fcm_token = 'stolen'
      where user_id = '70000000-0000-4000-8000-000000000001'$$,
    '42501', null, 'Bob cannot update Alice registration directly'
);

select throws_ok(
    $$insert into public.devices (user_id, fcm_token)
      values ('70000000-0000-4000-8000-000000000001', 'spoofed-owner')$$,
    '42501', null, 'Bob cannot insert a row with a chosen owner'
);

select is_empty(
    $$delete from public.devices
      where user_id = '70000000-0000-4000-8000-000000000001'
      returning id$$,
    'Bob cannot delete Alice registration'
);

reset role;
set local role service_role;

select results_eq(
    $$select user_id from public.devices
      where user_id in (
          '70000000-0000-4000-8000-000000000001',
          '70000000-0000-4000-8000-000000000002'
      ) order by user_id$$,
    array[
        '70000000-0000-4000-8000-000000000001'::uuid,
        '70000000-0000-4000-8000-000000000002'::uuid
    ],
    'The trusted push dispatcher can read both registrations'
);

reset role;
set local role anon;

select throws_ok(
    $$select public.register_device('anonymous-token')$$,
    '42501', null, 'Anonymous registration is denied'
);

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '70000000-0000-4000-8000-000000000002';

select lives_ok(
    $$select public.register_device('token-alice-v2')$$,
    'The same installation can switch from Alice to Bob'
);

reset role;

select results_eq(
    $$select user_id from public.devices where fcm_token = 'token-alice-v2'$$,
    array['70000000-0000-4000-8000-000000000002'::uuid],
    'A token has exactly one current owner'
);

select is_empty(
    $$select * from public.devices
      where user_id = '70000000-0000-4000-8000-000000000001'$$,
    'The old account no longer owns the transferred token'
);

set local role authenticated;

select results_eq(
    $$delete from public.devices
      where user_id = '70000000-0000-4000-8000-000000000002'
      returning fcm_token$$,
    array['token-alice-v2'::text],
    'Bob can remove his own registration'
);

set local request.jwt.claim.sub = '70000000-0000-4000-8000-000000000001';
do $$ begin
    perform public.register_device('token-alice-v3');
end $$;

reset role;
delete from auth.users
where id = '70000000-0000-4000-8000-000000000001';

select is_empty(
    $$select * from public.devices
      where user_id = '70000000-0000-4000-8000-000000000001'$$,
    'Deleting an account removes its device row'
);

select * from finish();
rollback;

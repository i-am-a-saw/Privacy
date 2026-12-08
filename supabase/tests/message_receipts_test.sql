begin;

create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;
select plan(43);

select has_table('public', 'message_receipts', 'Receipts table exists');

select columns_are('public', 'message_receipts',
    array['message_id', 'user_id', 'delivered_at', 'read_at'], 'Receipt columns match');

select ok((select relrowsecurity from pg_class
    where oid = 'public.message_receipts'::regclass), 'Receipt RLS is enabled');

select has_function('public', 'ack_messages', array['uuid[]', 'text'], 'Batch RPC exists');

select ok(not has_function_privilege('anon', 'public.ack_messages(uuid[],text)', 'EXECUTE'),
    'Anonymous callers cannot execute the RPC');

select ok(not has_table_privilege('anon', 'public.message_receipts', 'SELECT'),
    'Anonymous callers cannot read receipts');

select ok(not has_table_privilege('authenticated', 'public.message_receipts', 'INSERT'),
    'Clients cannot insert receipts directly');

select ok(not has_table_privilege('authenticated', 'public.message_receipts', 'UPDATE'),
    'Clients cannot update receipts directly');

select ok(not has_table_privilege('authenticated', 'public.message_receipts', 'DELETE'),
    'Clients cannot delete receipts directly');

select ok(not has_function_privilege('authenticated',
    'private.broadcast_receipt_to_sender()', 'EXECUTE'), 'Clients cannot forge broadcasts');

select has_trigger('public', 'message_receipts', 'message_receipts_broadcast',
    'Receipt changes have a broadcast trigger');

insert into auth.users (id, email) values
    ('92000000-0000-4000-8000-000000000001', 'receipts-alice@example.invalid'),
    ('92000000-0000-4000-8000-000000000002', 'receipts-bob@example.invalid'),
    ('92000000-0000-4000-8000-000000000003', 'receipts-carol@example.invalid');

insert into public.profiles (id, username) values
    ('92000000-0000-4000-8000-000000000001', 'receipts_alice'),
    ('92000000-0000-4000-8000-000000000002', 'receipts_bob'),
    ('92000000-0000-4000-8000-000000000003', 'receipts_carol');

insert into public.conversations (id, type, direct_key, created_by) values (
    '92000000-0000-4000-8000-000000000010', 'direct',
    '92000000-0000-4000-8000-000000000001:92000000-0000-4000-8000-000000000002', '92000000-0000-4000-8000-000000000001'
);
insert into public.conversation_members (conversation_id, user_id) values
    ('92000000-0000-4000-8000-000000000010', '92000000-0000-4000-8000-000000000001'),
    ('92000000-0000-4000-8000-000000000010', '92000000-0000-4000-8000-000000000002');
insert into public.messages (id, conversation_id, sender_id, payload) values
    ('92000000-0000-4000-8000-000000000101', '92000000-0000-4000-8000-000000000010',
     '92000000-0000-4000-8000-000000000001', convert_to('PRIVATE_RECEIPT_TEST', 'UTF8')),
    ('92000000-0000-4000-8000-000000000102', '92000000-0000-4000-8000-000000000010',
     '92000000-0000-4000-8000-000000000001', convert_to('PRIVATE_RECEIPT_TEST', 'UTF8'));

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '';

select throws_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], 'delivered')$$,
    '42501', null, 'A caller identity is required');

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000002';

select throws_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], 'unknown')$$,
    '22023', null, 'Unknown kind is rejected');

select throws_ok($$select public.ack_messages(null::uuid[], 'delivered')$$,
    '22023', null, 'Null batch is rejected');

select throws_ok($$select public.ack_messages(array[]::uuid[], 'delivered')$$,
    '22023', null, 'Empty batch is rejected');

select throws_ok($$select public.ack_messages(array_fill('92000000-0000-4000-8000-000000000101'::uuid, array[101]), 'delivered')$$,
    '22023', null, 'Oversized batch is rejected');

select throws_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101'::uuid, null], 'delivered')$$,
    '22023', null, 'Null array entry is rejected');

select throws_ok($$select public.ack_messages(array[['92000000-0000-4000-8000-000000000101'::uuid]], 'delivered')$$,
    '22023', null, 'Multidimensional batch is rejected');

select throws_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], null::text)$$,
    '22023', null, 'Null kind is rejected');

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000001';

select throws_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], 'delivered')$$,
    '42501', null, 'Senders cannot acknowledge their own messages');

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000003';

select throws_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], 'delivered')$$,
    '42501', null, 'A non-member cannot acknowledge a message');

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000002';

select throws_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101', '92000000-0000-4000-8000-000000000999']::uuid[], 'delivered')$$,
    '42501', null, 'A batch containing an unknown message is rejected');

select is((select count(*) from public.message_receipts), 0::bigint,
    'Rejected batches leave no partial receipts');

select lives_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], 'delivered')$$,
    'Bob acknowledges delivery');

select is((select count(*) from public.message_receipts), 1::bigint,
    'Bob reads his own receipt');

select ok((select delivered_at is not null and read_at is null
    from public.message_receipts where message_id = '92000000-0000-4000-8000-000000000101'),
    'Delivery does not imply reading');

select lives_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101', '92000000-0000-4000-8000-000000000101']::uuid[], 'delivered')$$,
    'Duplicate IDs and repeated delivery are accepted');

reset role;
create temporary table receipt_before as
select * from public.message_receipts
where message_id = '92000000-0000-4000-8000-000000000101'
    and user_id = '92000000-0000-4000-8000-000000000002';
grant select on receipt_before to authenticated;

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000002';

select lives_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], 'read')$$,
    'Bob advances the receipt to read');

select is((select delivered_at from public.message_receipts
    where message_id = '92000000-0000-4000-8000-000000000101'),
    (select delivered_at from receipt_before), 'First delivery time is preserved');

select ok((select read_at >= delivered_at from public.message_receipts
    where message_id = '92000000-0000-4000-8000-000000000101'), 'Read time follows delivery time');

reset role;
create temporary table read_before as
select * from public.message_receipts
where message_id = '92000000-0000-4000-8000-000000000101'
    and user_id = '92000000-0000-4000-8000-000000000002';
grant select on read_before to authenticated;

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000002';

select lives_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], 'delivered')$$,
    'Late delivery acknowledgements are harmless');

select lives_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101']::uuid[], 'read')$$,
    'Repeated read acknowledgements are harmless');

select is((select read_at from public.message_receipts where message_id = '92000000-0000-4000-8000-000000000101'),
    (select read_at from read_before), 'Retries preserve the first read time');

select lives_ok($$select public.ack_messages(array['92000000-0000-4000-8000-000000000101', '92000000-0000-4000-8000-000000000102']::uuid[], 'read')$$,
    'A batch handles an existing read and a newly read message');

select ok((select read_at is not null and delivered_at = read_at
    from public.message_receipts where message_id = '92000000-0000-4000-8000-000000000102'),
    'An initial read also records delivery');

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000001';

select is((select count(*) from public.message_receipts), 2::bigint,
    'The sender reads receipts for both messages');

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000003';

select is((select count(*) from public.message_receipts), 0::bigint,
    'An unrelated user reads no receipts');

reset role;
create temporary view receipt_events as
select * from realtime.messages
where event = 'receipt_updated' and payload ->> 'id' = '92000000-0000-4000-8000-000000000101';

select is((select count(*) from receipt_events), 2::bigint,
    'Only the initial delivery and first read emit broadcasts');

select ok((select bool_and(topic = 'user:92000000-0000-4000-8000-000000000001') from receipt_events),
    'Receipt broadcasts target only the original sender');

select ok((select bool_and(private and extension = 'broadcast') from receipt_events),
    'Receipt broadcasts are private Broadcast events');

select is((select payload from receipt_events where payload ->> 'read_at' is not null),
    (select jsonb_build_object('id', message_id, 'conversation_id', '92000000-0000-4000-8000-000000000010'::uuid,
        'user_id', user_id, 'delivered_at', delivered_at, 'read_at', read_at)
     from public.message_receipts where message_id = '92000000-0000-4000-8000-000000000101'),
    'Broadcast contains only receipt metadata, with server timestamps');

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000001';

set local realtime.topic = 'user:92000000-0000-4000-8000-000000000001';

select is((select count(*) from realtime.messages
    where event = 'receipt_updated' and payload ->> 'id' = '92000000-0000-4000-8000-000000000101'),
    2::bigint, 'The sender can authorize receipt events on their inbox');

reset role;
set local role authenticated;
set local request.jwt.claim.sub = '92000000-0000-4000-8000-000000000002';

set local realtime.topic = 'user:92000000-0000-4000-8000-000000000001';

select is((select count(*) from realtime.messages
    where event = 'receipt_updated' and payload ->> 'id' = '92000000-0000-4000-8000-000000000101'),
    0::bigint, 'The recipient cannot subscribe to the sender inbox');

reset role;

select * from finish();
rollback;

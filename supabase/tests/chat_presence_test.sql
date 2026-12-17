-- Checks Presence and Broadcast permissions on private chat topics.
begin;

create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(9);

insert into auth.users (id, email) values
    ('71000000-0000-4000-8000-000000000001', 'presence-alice@example.invalid'),
    ('71000000-0000-4000-8000-000000000002', 'presence-bob@example.invalid'),
    ('71000000-0000-4000-8000-000000000003', 'presence-carol@example.invalid');

insert into public.profiles (id, username) values
    ('71000000-0000-4000-8000-000000000001', 'presence_alice'),
    ('71000000-0000-4000-8000-000000000002', 'presence_bob'),
    ('71000000-0000-4000-8000-000000000003', 'presence_carol');

insert into public.conversations (id, type, direct_key, created_by)
values (
    '71000000-0000-4000-8000-000000000010',
    'direct',
    '71000000-0000-4000-8000-000000000001:71000000-0000-4000-8000-000000000002',
    '71000000-0000-4000-8000-000000000001'
);

insert into public.conversation_members (conversation_id, user_id) values
    ('71000000-0000-4000-8000-000000000010', '71000000-0000-4000-8000-000000000001'),
    ('71000000-0000-4000-8000-000000000010', '71000000-0000-4000-8000-000000000002');

-- Give both rows the same topic and event to verify access to both extensions.
insert into realtime.messages (topic, extension, payload, event, private) values
    ('chat:71000000-0000-4000-8000-000000000010', 'presence', '{}', 'presence_probe', true),
    ('chat:71000000-0000-4000-8000-000000000010', 'broadcast', '{}', 'presence_probe', true);

set local role authenticated;
set local realtime.topic = 'chat:71000000-0000-4000-8000-000000000010';
set local request.jwt.claim.sub = '71000000-0000-4000-8000-000000000001';

select lives_ok(
    $$insert into realtime.messages (topic, extension, payload, event, private)
      values (
          'chat:71000000-0000-4000-8000-000000000010',
          'presence', '{}', 'alice_track', true
      )$$,
    'Alice can publish Presence in her conversation'
);

set local request.jwt.claim.sub = '71000000-0000-4000-8000-000000000002';

select results_eq(
    $$select extension::text
      from realtime.messages
      where topic = 'chat:71000000-0000-4000-8000-000000000010'
        and event = 'presence_probe'
      order by extension::text$$,
    array['broadcast'::text, 'presence'::text],
    'Bob can receive Broadcast and Presence on his chat topic'
);

select lives_ok(
    $$insert into realtime.messages (topic, extension, payload, event, private)
      values (
          'chat:71000000-0000-4000-8000-000000000010',
          'broadcast', '{"user_id":"71000000-0000-4000-8000-000000000002"}', 'typing', true
      )$$,
    'Bob can publish typing Broadcast in his conversation'
);

set local request.jwt.claim.sub = '71000000-0000-4000-8000-000000000003';

select is_empty(
    $$select id from realtime.messages
      where topic = 'chat:71000000-0000-4000-8000-000000000010'
        and extension in ('presence', 'broadcast')$$,
    'Carol is denied Presence and Broadcast reads in Alice and Bob''s conversation'
);

select throws_ok(
    $$insert into realtime.messages (topic, extension, payload, event, private)
      values (
          'chat:71000000-0000-4000-8000-000000000010',
          'presence', '{}', 'carol_track', true
      )$$,
    '42501', null,
    'Carol is denied Presence publishing in Alice and Bob''s conversation'
);

select throws_ok(
    $$insert into realtime.messages (topic, extension, payload, event, private)
      values (
          'chat:71000000-0000-4000-8000-000000000010',
          'broadcast', '{"user_id":"71000000-0000-4000-8000-000000000003"}', 'typing', true
      )$$,
    '42501', null,
    'Carol is denied typing Broadcast in Alice and Bob''s conversation'
);

set local request.jwt.claim.sub = '71000000-0000-4000-8000-000000000001';
set local realtime.topic = 'chat:71000000-0000-4000-8000-000000000011';

select is_empty(
    $$select id from realtime.messages
      where topic = 'chat:71000000-0000-4000-8000-000000000010'
        and extension in ('presence', 'broadcast')$$,
    'Alice is denied Presence and Broadcast reads through an unrelated requested topic'
);

select is(
    private.can_access_chat_presence('chat:not-a-uuid'),
    false,
    'A malformed topic returns false without raising a cast error'
);

reset role;
set local role anon;
set local request.jwt.claim.sub = '';
set local realtime.topic = 'chat:71000000-0000-4000-8000-000000000010';

select is_empty(
    $$select id from realtime.messages
      where topic = 'chat:71000000-0000-4000-8000-000000000010'
        and extension in ('presence', 'broadcast')$$,
    'An anonymous client is denied chat Presence and Broadcast reads'
);

reset role;
select * from finish();
rollback;

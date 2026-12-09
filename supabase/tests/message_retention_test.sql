begin;

create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;
select plan(16);

select has_function('private', 'prune_chat_messages', array['timestamptz'],
    'Retention function exists');
select ok(not has_function_privilege(
    'anon', 'private.prune_chat_messages(timestamptz)', 'EXECUTE'
), 'Anonymous callers cannot start cleanup');
select ok(not has_function_privilege(
    'authenticated', 'private.prune_chat_messages(timestamptz)', 'EXECUTE'
), 'Signed-in clients cannot start cleanup');
select is(
    (select schedule from cron.job where jobname = 'prune-chat-messages'),
    '0 3 * * *', 'The job is scheduled daily'
);
select is(
    (select command from cron.job where jobname = 'prune-chat-messages'),
    'select private.prune_chat_messages();', 'Cron calls the retention function'
);
select is(
    (select username from cron.job where jobname = 'prune-chat-messages'),
    'postgres', 'Cron runs as the migration owner'
);

insert into auth.users (id, email) values
    ('93000000-0000-4000-8000-000000000001', 'retention-alice@example.invalid'),
    ('93000000-0000-4000-8000-000000000002', 'retention-bob@example.invalid');

insert into public.profiles (id, username) values
    ('93000000-0000-4000-8000-000000000001', 'retention_alice'),
    ('93000000-0000-4000-8000-000000000002', 'retention_bob');

insert into public.conversations (id, type, direct_key, created_by) values
    (
        '93000000-0000-4000-8000-000000000010', 'direct',
        '93000000-0000-4000-8000-000000000001:93000000-0000-4000-8000-000000000002',
        '93000000-0000-4000-8000-000000000001'
    ),
    (
        '93000000-0000-4000-8000-000000000011', 'group', null,
        '93000000-0000-4000-8000-000000000001'
    ),
    (
        '93000000-0000-4000-8000-000000000012', 'direct', 'retention-missing-peer',
        '93000000-0000-4000-8000-000000000001'
    );

insert into public.conversation_members (conversation_id, user_id) values
    ('93000000-0000-4000-8000-000000000010', '93000000-0000-4000-8000-000000000001'),
    ('93000000-0000-4000-8000-000000000010', '93000000-0000-4000-8000-000000000002'),
    ('93000000-0000-4000-8000-000000000011', '93000000-0000-4000-8000-000000000001'),
    ('93000000-0000-4000-8000-000000000011', '93000000-0000-4000-8000-000000000002'),
    ('93000000-0000-4000-8000-000000000012', '93000000-0000-4000-8000-000000000001');

create temporary table retention_cases (
    label text primary key,
    message_id uuid not null,
    conversation_id uuid not null,
    created_at timestamptz not null,
    delivered_at timestamptz,
    should_delete boolean not null
) on commit drop;

insert into retention_cases
select
    label,
    ('93000000-0000-4000-8000-00000000010' || case_id)::uuid,
    ('93000000-0000-4000-8000-00000000001' || chat_id)::uuid,
    timestamptz '2000-02-01 00:00:00+00' - age_at_run,
    timestamptz '2000-02-01 00:00:00+00' - delivery_age,
    should_delete
from (values
    ('delivered exactly seven days ago', 1, 0, interval '10 days', interval '7 days', true),
    ('delivered one second inside grace', 2, 0, interval '9 days',
        interval '7 days' - interval '1 second', false),
    ('undelivered exactly thirty days old', 3, 0, interval '30 days', null, true),
    ('undelivered one second inside limit', 4, 0,
        interval '30 days' - interval '1 second', null, false),
    ('late delivery gets full grace', 5, 0, interval '40 days', interval '1 day', false),
    ('old group message', 6, 1, interval '40 days', interval '20 days', false),
    ('conversation without a recipient', 7, 2, interval '40 days', null, false),
    ('fresh undelivered message', 8, 0, interval '1 day', null, false)
) as cases(label, case_id, chat_id, age_at_run, delivery_age, should_delete);

insert into public.messages (id, conversation_id, sender_id, payload, created_at)
select message_id, conversation_id, '93000000-0000-4000-8000-000000000001',
    convert_to('retention test', 'UTF8'), created_at
from retention_cases;

insert into public.message_receipts (message_id, user_id, delivered_at)
select message_id, '93000000-0000-4000-8000-000000000002', delivered_at
from retention_cases where delivered_at is not null;

select lives_ok(
    $$select private.prune_chat_messages('2000-02-01 00:00:00+00')$$,
    'Cleanup succeeds'
);

select is(
    exists (select 1 from public.messages as m where m.id = c.message_id),
    not c.should_delete,
    c.label
)
from retention_cases as c
order by c.message_id;

select is(
    (select count(*) from public.message_receipts as r
     join retention_cases as c on c.message_id = r.message_id
     where c.should_delete),
    0::bigint, 'Deleting a message cascades to its receipt'
);

select * from finish();
rollback;

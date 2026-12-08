begin;

create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(14);

select has_function(
    'private', 'enqueue_message_push', array[]::text[],
    'Private webhook function exists'
);

select has_trigger(
    'public', 'messages', 'message_push_dispatch',
    'Messages have the push webhook trigger'
);

select ok(
    not has_function_privilege('anon', 'private.enqueue_message_push()', 'EXECUTE'),
    'Anonymous callers cannot execute the trigger function'
);

select ok(
    not has_function_privilege('authenticated', 'private.enqueue_message_push()', 'EXECUTE'),
    'Clients cannot execute the trigger function'
);

-- Environment settings are changed only inside this rolled-back test.
delete from vault.secrets
where name in ('push_webhook_url', 'push_webhook_secret');

insert into auth.users (id, email) values
    ('80000000-0000-4000-8000-000000000001', 'push-alice@example.invalid'),
    ('80000000-0000-4000-8000-000000000002', 'push-bob@example.invalid');

insert into public.profiles (id, username) values
    ('80000000-0000-4000-8000-000000000001', 'push_tap_alice'),
    ('80000000-0000-4000-8000-000000000002', 'push_tap_bob');

insert into public.conversations (id, type, direct_key, created_by) values (
    '80000000-0000-4000-8000-000000000003',
    'direct',
    '80000000-0000-4000-8000-000000000001:80000000-0000-4000-8000-000000000002',
    '80000000-0000-4000-8000-000000000001'
);

insert into public.conversation_members (conversation_id, user_id) values
    ('80000000-0000-4000-8000-000000000003', '80000000-0000-4000-8000-000000000001'),
    ('80000000-0000-4000-8000-000000000003', '80000000-0000-4000-8000-000000000002');

insert into public.messages (id, conversation_id, sender_id, payload) values (
    '80000000-0000-4000-8000-000000000010',
    '80000000-0000-4000-8000-000000000003',
    '80000000-0000-4000-8000-000000000001',
    convert_to('KEEP_THIS_PRIVATE', 'UTF8')
);

select is(
    (select count(*) from net.http_request_queue
     where convert_from(body, 'UTF8')::jsonb #>> '{record,id}'
         = '80000000-0000-4000-8000-000000000010'),
    0::bigint,
    'Unconfigured environments do not enqueue webhooks'
);

do $$ begin
    perform vault.create_secret('https://push-test.invalid/functions/v1/push-dispatch', 'push_webhook_url');
    perform vault.create_secret(
        'unit-test-webhook-secret-0123456789', 'push_webhook_secret'
    );
end $$;

insert into public.messages (id, conversation_id, sender_id, payload) values (
    '80000000-0000-4000-8000-000000000011',
    '80000000-0000-4000-8000-000000000003',
    '80000000-0000-4000-8000-000000000001',
    convert_to('KEEP_THIS_PRIVATE', 'UTF8')
);

create temporary view queued_push as
select * from net.http_request_queue
where convert_from(body, 'UTF8')::jsonb #>> '{record,id}'
    = '80000000-0000-4000-8000-000000000011';

select is((select count(*) from queued_push), 1::bigint, 'One webhook is queued');

select is(
    (select url from queued_push), 'https://push-test.invalid/functions/v1/push-dispatch',
    'Webhook uses the configured URL'
);

select is((select method from queued_push), 'POST', 'Webhook uses POST');

select is(
    (select headers ->> 'Content-Type' from queued_push), 'application/json',
    'Webhook sends JSON'
);

select is(
    (select headers ->> 'x-webhook-secret' from queued_push),
    'unit-test-webhook-secret-0123456789',
    'Webhook includes its server-side authentication secret'
);

select is(
    (select convert_from(body, 'UTF8')::jsonb from queued_push),
    jsonb_build_object(
        'type', 'INSERT',
        'schema', 'public',
        'table', 'messages',
        'record', jsonb_build_object('id', '80000000-0000-4000-8000-000000000011')
    ),
    'Webhook contains only event metadata and message ID'
);

select ok(
    (select position('KEEP_THIS_PRIVATE' in convert_from(body, 'UTF8')) = 0
     from queued_push),
    'Message contents are absent from the webhook body'
);

insert into public.messages (id, conversation_id, sender_id, payload) values (
    '80000000-0000-4000-8000-000000000011',
    '80000000-0000-4000-8000-000000000003',
    '80000000-0000-4000-8000-000000000001',
    convert_to('KEEP_THIS_PRIVATE', 'UTF8')
) on conflict (id) do nothing;

select is(
    (select count(*) from queued_push), 1::bigint,
    'An ignored duplicate insert does not enqueue another webhook'
);

update public.messages
set payload = convert_to('CHANGED_PRIVATE', 'UTF8')
where id = '80000000-0000-4000-8000-000000000011';

select is(
    (select count(*) from queued_push), 1::bigint,
    'Updates do not enqueue insert webhooks'
);

select * from finish();
rollback;

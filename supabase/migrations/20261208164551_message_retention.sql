create extension if not exists pg_cron;

create function private.prune_chat_messages(
    as_of timestamptz default statement_timestamp()
)
returns integer
language sql
security invoker
set search_path = ''
as $$
    with candidates as (
        select m.id
        from public.messages as m
        join public.conversations as c on c.id = m.conversation_id
        cross join lateral (
            select
                count(*) as recipient_count,
                count(r.delivered_at) as delivered_count,
                max(r.delivered_at) as last_delivery
            from public.conversation_members as cm
            left join public.message_receipts as r
                on r.message_id = m.id and r.user_id = cm.user_id
            where cm.conversation_id = m.conversation_id
                and cm.user_id <> m.sender_id
        ) as delivery
        where c.type = 'direct'
            and m.created_at <= as_of - interval '168 hours'
            and delivery.recipient_count > 0
            and (
                (
                    delivery.delivered_count = delivery.recipient_count
                    and delivery.last_delivery <= as_of - interval '168 hours'
                )
                or (
                    delivery.delivered_count < delivery.recipient_count
                    and m.created_at <= as_of - interval '720 hours'
                )
            )
        order by m.created_at, m.id
        limit 1000
        for update of m skip locked
    ),
    deleted as (
        delete from public.messages as m
        using candidates
        where m.id = candidates.id
        returning m.id
    )
    select count(*)::integer from deleted;
$$;

revoke execute on function private.prune_chat_messages(timestamptz)
from public, anon, authenticated, service_role;

select cron.alter_job(
    cron.schedule(
        'prune-chat-messages',
        '0 3 * * *',
        $job$select private.prune_chat_messages();$job$
    ),
    active := false
);

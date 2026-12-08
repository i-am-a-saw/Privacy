create table public.message_receipts (
    message_id uuid not null references public.messages(id) on delete cascade,
    user_id uuid not null references public.profiles(id) on delete cascade,
    delivered_at timestamptz not null default clock_timestamp(),
    read_at timestamptz,
    primary key (message_id, user_id),
    constraint message_receipts_time_order check (
        read_at is null or read_at >= delivered_at
    )
);

create index message_receipts_by_user
on public.message_receipts (user_id, message_id);

alter table public.message_receipts enable row level security;

revoke all on table public.message_receipts
from public, anon, authenticated;

grant select on table public.message_receipts to authenticated;
grant all on table public.message_receipts to service_role;

create policy message_receipts_select_participants
on public.message_receipts for select to authenticated
using (
    user_id = (select auth.uid())
    or exists (
        select 1 from public.messages as m
        where m.id = message_id and m.sender_id = (select auth.uid())
    )
);

create function public.ack_messages(ids uuid[], kind text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_user uuid := auth.uid();
    v_now timestamptz;
begin
    if v_user is null then
        raise exception using errcode = '42501', message = 'Authentication required';
    end if;

    if $2 is null or $2 not in ('delivered', 'read') then
        raise exception using errcode = '22023', message = 'Invalid receipt kind';
    end if;

    if $1 is null or cardinality($1) not between 1 and 100
        or array_ndims($1) is distinct from 1
    then
        raise exception using errcode = '22023', message = 'Invalid receipt batch';
    end if;

    if array_position($1, null) is not null then
        raise exception using errcode = '22023', message = 'Invalid receipt batch';
    end if;

    if exists (
        select 1
        from unnest($1) as requested(id)
        left join public.messages as m on m.id = requested.id
        where m.id is null or m.sender_id = v_user
            or not exists (
                select 1 from public.conversation_members as cm
                where cm.conversation_id = m.conversation_id and cm.user_id = v_user
            )
    ) then
        raise exception using errcode = '42501', message = 'Receipt not permitted';
    end if;

    v_now := clock_timestamp();
    insert into public.message_receipts (message_id, user_id, delivered_at, read_at)
    select requested.id, v_user, v_now,
        case when $2 = 'read' then v_now else null end
    from (select distinct unnest($1) as id) as requested
    order by requested.id
    on conflict (message_id, user_id) do update
    set read_at = greatest(message_receipts.delivered_at, excluded.read_at)
    where message_receipts.read_at is null and excluded.read_at is not null;
end;
$$;

revoke execute on function public.ack_messages(uuid[], text)
from public, anon, authenticated, service_role;
grant execute on function public.ack_messages(uuid[], text) to authenticated;

create function private.broadcast_receipt_to_sender()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_sender uuid;
    v_conversation uuid;
begin
    if tg_op = 'UPDATE' and new is not distinct from old then
        return new;
    end if;

    select sender_id, conversation_id into v_sender, v_conversation
    from public.messages where id = new.message_id;

    perform realtime.send(
        jsonb_build_object(
            'id', new.message_id,
            'conversation_id', v_conversation,
            'user_id', new.user_id,
            'delivered_at', new.delivered_at,
            'read_at', new.read_at
        ),
        'receipt_updated',
        'user:' || v_sender::text,
        true
    );
    return new;
end;
$$;

revoke execute on function private.broadcast_receipt_to_sender()
from public, anon, authenticated, service_role;

create trigger message_receipts_broadcast
after insert or update on public.message_receipts
for each row execute function private.broadcast_receipt_to_sender();

notify pgrst, 'reload schema';

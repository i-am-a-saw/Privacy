create table public.devices (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    fcm_token text not null,
    last_seen_at timestamptz not null default clock_timestamp(),

    constraint devices_one_per_user unique (user_id),
    constraint devices_fcm_token_unique unique (fcm_token),
    constraint devices_fcm_token_valid check (
        char_length(fcm_token) between 1 and 4096
        and fcm_token !~ '[[:space:]]'
    )
);

alter table public.devices enable row level security;

revoke all on table public.devices
from public, anon, authenticated, service_role;

grant select, delete on table public.devices
to authenticated, service_role;

create policy devices_select_own
on public.devices for select to authenticated
using ((select auth.uid()) = user_id);

create policy devices_delete_own
on public.devices for delete to authenticated
using ((select auth.uid()) = user_id);

create function public.register_device(fcm_token text)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
    v_owner uuid := auth.uid();
    v_token text := pg_catalog.btrim($1);
begin
    if v_owner is null then
        raise exception using
            errcode = '42501',
            message = 'Authentication required';
    end if;

    if v_token is null
        or pg_catalog.char_length(v_token) not between 1 and 4096
        or v_token ~ '[[:space:]]'
    then
        raise exception using
            errcode = '22023',
            message = 'Invalid FCM token';
    end if;

    perform pg_catalog.pg_advisory_xact_lock(
        pg_catalog.hashtextextended('privacy:fcm:' || v_token, 0)
    );

    perform u.id
    from auth.users as u
    where u.id = v_owner
        or u.id in (
            select d.user_id from public.devices as d
            where d.fcm_token = v_token
        )
    order by u.id
    for update;

    delete from public.devices as d
    where d.fcm_token = v_token and d.user_id <> v_owner;

    insert into public.devices (user_id, fcm_token, last_seen_at)
    values (v_owner, v_token, pg_catalog.clock_timestamp())
    on conflict on constraint devices_one_per_user
    do update set
        fcm_token = excluded.fcm_token,
        last_seen_at = excluded.last_seen_at;
end;
$$;

revoke execute on function public.register_device(text)
from public, anon, authenticated;

grant execute on function public.register_device(text)
to authenticated;

notify pgrst, 'reload schema';

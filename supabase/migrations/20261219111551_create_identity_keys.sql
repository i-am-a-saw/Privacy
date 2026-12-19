create table public.identity_keys (
    user_id uuid primary key references public.profiles(id) on delete cascade,
    agreement_key bytea not null
        constraint identity_keys_agreement_length check (octet_length(agreement_key) = 32),
    signing_key bytea not null
        constraint identity_keys_signing_length check (octet_length(signing_key) = 32),
    algorithm text not null
        constraint identity_keys_algorithm check (algorithm = 'a1-v1'),
    created_at timestamptz not null default now()
);

alter table public.identity_keys enable row level security;

revoke all on table public.identity_keys from public, anon, authenticated;
grant select on table public.identity_keys to authenticated;
grant insert (user_id, agreement_key, signing_key, algorithm),
      update (user_id, agreement_key, signing_key, algorithm)
on table public.identity_keys to authenticated;

create policy identity_keys_select_own
on public.identity_keys for select to authenticated
using ((select auth.uid()) = user_id);

create policy identity_keys_update_own
on public.identity_keys for update to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

create policy identity_keys_insert_own
on public.identity_keys for insert to authenticated
with check ((select auth.uid()) = user_id);

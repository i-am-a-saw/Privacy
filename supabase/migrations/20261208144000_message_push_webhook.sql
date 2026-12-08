create extension if not exists pg_net;

create function private.enqueue_message_push()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_url text;
    v_secret text;
begin
    select decrypted_secret into v_url
    from vault.decrypted_secrets
    where name = 'push_webhook_url';

    select decrypted_secret into v_secret
    from vault.decrypted_secrets
    where name = 'push_webhook_secret';

    if nullif(btrim(v_url), '') is null
        or nullif(btrim(v_secret), '') is null
    then
        return new;
    end if;

    perform net.http_post(
        url := v_url,
        headers := jsonb_build_object(
            'Content-Type', 'application/json',
            'x-webhook-secret', v_secret
        ),
        body := jsonb_build_object(
            'type', 'INSERT',
            'schema', 'public',
            'table', 'messages',
            'record', jsonb_build_object('id', new.id)
        ),
        timeout_milliseconds := 15000
    );

    return new;
end;
$$;

revoke execute on function private.enqueue_message_push()
from public, anon, authenticated, service_role;

create trigger message_push_dispatch
after insert on public.messages
for each row
execute function private.enqueue_message_push();

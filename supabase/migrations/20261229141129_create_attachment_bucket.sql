insert into storage.buckets (
    id, name, public, file_size_limit, allowed_mime_types
) values (
    'attachments', 'attachments', false, 50000000,
    array['application/octet-stream']::text[]
);

create function private.attachment_conversation_id(object_name text)
returns uuid
language sql
immutable
strict
set search_path = ''
as $$
    select case
        when object_name ~ (
            '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/'
            || '[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$'
        )
        then split_part(object_name, '/', 1)::uuid
    end;
$$;

comment on function private.attachment_conversation_id(text) is
    'Returns the conversation UUID for a canonical attachment key, or NULL for an invalid key.';

revoke execute on function private.attachment_conversation_id(text)
from public, anon;

grant execute on function private.attachment_conversation_id(text)
to authenticated;

create policy attachments_insert_member
on storage.objects
for insert
to authenticated
with check (
    bucket_id = 'attachments'
    and private.is_member(private.attachment_conversation_id(name))
);

create policy attachments_select_member
on storage.objects
for select
to authenticated
using (
    bucket_id = 'attachments'
    and private.is_member(private.attachment_conversation_id(name))
);
create function private.can_access_chat_presence(channel_topic text)
returns boolean
language sql
stable
set search_path = ''
as $$
    select case
        when channel_topic ~ '^chat:[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$'
        then private.is_member(substr(channel_topic, 6)::uuid)
        else false
    end;
$$;

comment on function private.can_access_chat_presence(text) is
    'Returns whether the authenticated user belongs to the conversation identified by a chat Presence topic. Returns false for malformed topics.';

revoke execute on function private.can_access_chat_presence(text)
from public, anon;

grant execute on function private.can_access_chat_presence(text)
to authenticated;

create policy chat_presence_select_members
on realtime.messages
for select
to authenticated
using (
    extension = 'presence'
    and topic = (select realtime.topic())
    and (select private.can_access_chat_presence(realtime.topic()))
);

create policy chat_presence_insert_members
on realtime.messages
for insert
to authenticated
with check (
    extension = 'presence'
    and topic = (select realtime.topic())
    and (select private.can_access_chat_presence(realtime.topic()))
);

create policy chat_broadcast_select_members
on realtime.messages
for select
to authenticated
using (
    extension = 'broadcast'
    and topic = (select realtime.topic())
    and (select private.can_access_chat_presence(realtime.topic()))
);

create policy chat_broadcast_insert_members
on realtime.messages
for insert
to authenticated
with check (
    extension = 'broadcast'
    and topic = (select realtime.topic())
    and (select private.can_access_chat_presence(realtime.topic()))
);

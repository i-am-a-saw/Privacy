create policy allow_direct_peers_to_read_identity_key
on public.identity_keys
for select
to authenticated
using (
    exists (
        select 1
        from public.conversation_members as peer
        join public.conversations as chat
            on chat.id = peer.conversation_id
        where peer.user_id = identity_keys.user_id
            and chat.type = 'direct'
            and private.is_member(chat.id)
    )
);
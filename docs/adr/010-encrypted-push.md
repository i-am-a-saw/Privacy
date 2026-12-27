# ADR-010: Send small encrypted messages through FCM

## Status

Accepted, 2026-12-27. Updates the push format from [ADR-006](006-push-payloads.md).

## Context

An FCM push used to tell the phone only which message to fetch. If the
phone could reach FCM but had trouble reaching Supabase, the notification
had to wait. Direct messages are now encrypted before they reach the
server, so the push can carry the same envelope Supabase stores.

## Decision

Send the Base64-encoded `a1-v1` envelope and server timestamp along with
the message and chat IDs when the FCM data fits within 4,000 bytes. Count
the UTF-8 bytes after Base64 encoding and JSON serialization. Larger
messages and legacy `none-v0` messages use the IDs-only payload.

On Android, use the saved chat and the sender's pinned key to verify and
decrypt the envelope. Save the message before showing a notification.
If the chat or key is missing, the key has changed, or the envelope fails
verification or decryption, fetch through the regular inbox sync.
Notification previews still follow the recipient's setting.

## Consequences

- A short message can produce a notification while Supabase is unreachable
  from the receiving phone.
- FCM sees routing information and, when included, the server timestamp
  and ciphertext. The phone recovers the message text.
- Pushes can arrive out of order. Only paged inbox sync moves the catch-up
  cursor, so a newer push cannot skip an older message.

## Validation

On a phone and emulator, a short message produced a notification with
Supabase blocked on the recipient. A larger message arrived after the
recipient reconnected and fetched it.

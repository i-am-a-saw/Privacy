# ADR-006: Keep message content out of FCM in milestone 3

## Status

Accepted, 2026-12-08

The Phase A payload format is recorded in [ADR-010](010-encrypted-push.md).

## Context

FCM wakes the application when a recipient is offline.
Message contents must not be disclosed to the push provider.

## Decision

In milestone 3, send high-priority data messages containing only
`type`, `conversationId`, and `messageId`.
Do not include a notification body, message text, or profile names.

Keep the Firebase service account on the server. Authenticate database
webhooks with a separate secret. Remove device registrations only after
an explicit FCM UNREGISTERED response.

The Android handler will schedule expedited WorkManager synchronization
before displaying a notification. That client work belongs to a later
step of milestone 3.

In milestone 4, extend the push payload to support encrypted message
content after end-to-end encryption is implemented. Never put plaintext
message content into FCM.

## Consequences

- FCM receives routing tokens and message/conversation identifiers.
- Milestone 3 requires a backend fetch before a message can be displayed.
- Push acceptance does not prove delivery to the device.
- The webhook does not provide a durable retry queue

# ADR-008: Control chat sharing and notification previews on the device

## Status

Accepted, 2026-12-18

## Context

Users need separate controls for read receipts, typing, per-chat Presence,
and notification previews. An offline device can already have read
receipts queued when the user changes a setting.

## Decision

Store the choices in Preferences DataStore on each installation. Enable
read receipts, typing, and per-chat Presence by default. Start with
notification previews off. Clear the choices during sign-out alongside
other local account data. [ADR-004](004-sign-out-policy.md)

Sharing is one-way. A user who turns off read receipts, typing, or Presence
can still see the activity their peer chooses to share. Typing and Presence
are independent. A device can broadcast typing in the open chat with its
own Presence hidden.

Disabling read receipts stops new read requests and reduces queued,
unacknowledged reads to delivery. Delivery acknowledges local storage and
supports server retention. A read receipt the server has already accepted
remains visible to the sender. After re-enabling read sharing, a new message
visibility event can queue a read receipt. [ADR-007](007-message-retention.md)

Apply the preview choice when the app posts a new notification. Build
previews on the device from saved messages and supply a generic public
version to Android. FCM carries routing data. [ADR-006](006-push-payloads.md)

## Consequences

- Two installations using the same account can have different choices.
- A notification already posted keeps the content it had when posted.
- A temporary preference read failure disables sharing and previews until the read succeeds.

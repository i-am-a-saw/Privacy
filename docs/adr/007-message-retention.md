# ADR-007: Expire messages from the server mailbox

## Status

Accepted

## Context

The server holds messages while recipients need to fetch them.
A recipient can acknowledge delivery before sending a read receipt,
and some recipients may never reconnect.

## Decision

For direct chats, keep a fully delivered message for seven days after
the last recipient acknowledges delivery. Use `delivered_at` to make
this decision. Turning off read receipts does not affect retention.

A message that still has a recipient without a delivery acknowledgement
becomes eligible for cleanup 30 days after its server creation time.

Check only conversation members other than the sender. Keep messages
with no eligible recipient for investigation. Group retention will be
defined when group messaging is implemented.

Run cleanup daily at 03:00 UTC and delete up to 1,000 eligible messages
per run, oldest first. Install the job paused and enable it once the
Android client acknowledges delivery after committing messages to Room.

## Consequences

- Late read receipts can arrive during the delivery grace period.
- Recipients who stay offline past expiration may miss a message.
- Deleting a server message also deletes its server receipt rows.
- Copies already stored on devices remain in local chat history.

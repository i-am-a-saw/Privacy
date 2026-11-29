# ADR-005: Serialize the outbox per account and conversation

## Status

Accepted, 2026-11-29

## Context

Outgoing messages are stored in Room before WorkManager scheduling.
A process can stop between those two writes. New messages can also
arrive while an outbox worker is finishing.

## Decision

Assign strictly increasing local timestamps to outgoing messages in
each conversation, inside the same transaction that inserts the row.
Clamp equal or backward clock values above the previous outgoing time.

Use one unique WorkManager chain per account and conversation, with
APPEND_OR_REPLACE. Each worker selects the oldest PENDING row and sends
it before selecting another. A transient failure retries the worker
and blocks later messages. A permanently rejected message becomes
FAILED and leaves the pending queue.

Reuse the stored message UUID for every network retry. Mark the local
row SENT only after receiving the server acknowledgement.

Include the account ID in work inputs, unique names, and cancellation
tags. Workers verify the active account. Cancel account work on
sign-out or account changes.

Recover PENDING conversations at startup and on inbox connection.
Await WorkManager enqueue operations after the Room commit. Recovery
covers an interruption between the two durable writes.

Run Realtime in the foreground. Inbox events trigger catch-up; startup
and connections also enqueue one-time inbox work. Do not poll periodically.

## Consequences

- Workers for the same conversation do not send concurrently.
- Separate conversations may send concurrently.
- Appended drain workers may find an already empty queue and finish.
- Pending timestamps can be slightly ahead of the device clock.
- Server timestamps determine the order of acknowledged messages.
- Normal process death preserves both the Room queue and scheduled work.
- Force-stopped applications resume work after being opened again.

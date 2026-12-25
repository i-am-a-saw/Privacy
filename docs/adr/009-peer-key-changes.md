# ADR-009: Require acknowledgement before replacing peer keys

## Status

Accepted, 2026-12-25

## Context

The app pins each peer's public agreement and signing keys locally for the
signed-in account. A peer can publish a new pair after reinstalling the app.
The same mismatch can also indicate an unexpected identity change.

## Decision

Keep the original pin when a lookup reports a different key pair. Mark it as
changed, show a warning in the conversation, and block new sends and retries.
Pending messages cannot upload once their key lookup reports the change.

Require the user to confirm the change before fetching and saving the
currently published keys. Store the new pin as unverified and clear the old
verification timestamp. The user can verify the new pair by comparing safety
numbers. Dismissing the confirmation or failing to fetch valid replacement
keys leaves the original pin blocked.

## Consequences

- Users can still read cached history and edit their draft while sending is blocked.
- Messages that already failed need a manual retry after acknowledgement.
- Trust in the replacement pair is established separately from accepting the change.

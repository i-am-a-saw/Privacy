# Privacy threat model

## Scope and current state

This document covers direct text messages in Milestone 4 Phase A. Phase A is
educational and unaudited. New direct messages use a1-v1. The app reads existing 
none-v0 server rows during Phase A so older conversations remain visible. 
Before Phase B is enabled for real users, remote none-v0 reads will be retired. 
Copies already saved in Room remain part of local history.

## Assets and attackers

- **Assets** - Message text, private identity keys, pinned peer keys, account
  sessions, and metadata such as chat membership, timestamps, and receipts.
- **Supabase operator or compromised backend** - Can read server data, supply
  public keys, and alter, replay, withhold or delete server records.
- **Network attacker** - Can observe or interfere with traffic in transit.
  TLS protects traffic to the service endpoints. FCM can see the data it relays.
- **Device attacker** - May gain access to local storage or to an unlocked phone.
  A compromised Android process may read plaintext while the app uses it.

## Phase A protection goals

- **Confidentiality** - Encrypt each new `a1-v1` message on the sender's device
  using the recipient's X25519 public key with HPKE. Supabase stores the 
  encrypted envelope. FCM carries the envelope when it fits and IDs otherwise.
- **Integrity and sender authentication** - Verify the Ed25519 signature over
  the header and ciphertext using the pinned sender key. Check the sender,
  recipient, conversation, and message ID against the expected delivery
  context. Reject mismatches and show an undecryptable message placeholder.
- **Peer key continuity** - Pin the first key pair received for each peer.
  Block sending when the server presents a different pair until the user
  resolves the change. Comparing safety numbers through a trusted channel
  lets both users check that their keys match.
- **Private key storage** - Store private identity key bytes only in wrapped
  form. Use a non-exportable AES0GCM wrapping key in Android Keystore.

## Accepted limits

- Before safety number verification, the first key lookup relies on trust on 
  first use. A malicious key supplied on first contact can be pinned.
- Phase A has no forward security against recipient key compromise. If someone
  obtains Bob's X25519 private key, they can decrypt any retained ciphertext
  originally encrypted to that key.
- Supabase still sees account and delivery metadata. FCM still sees routing
  data and push timing. Either service can interrupt delivery.
- Local message history, notification previews visible on the device, and
  copies kept by recipients remain outside the envelope's protection.
- Legacy `none-v0` rows remain readable by the server. Server retention
  controls how long mailbox copies remain eligible for delivery. Copies on
  recipient device can persist after server deletion.

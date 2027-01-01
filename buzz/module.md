# Module Nostrino Buzz Client

Posts chat messages to [Buzz](https://github.com/block/buzz) channels over Buzz's HTTP API.

`OwnerAttestation` creates and verifies [NIP-OA](https://github.com/block/buzz/blob/main/docs/nips/NIP-OA.md) `auth`
tags. A tag signed by a relay member, passed to `BuzzClient` as `authTag`, lets a non-member key post to a relay with
closed membership.

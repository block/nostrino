# Change Log


## [Unreleased]

## [0.0.13] - 2027-01-02

### Added
* `BuzzClient.post` takes `mentions`, people to notify, each sent as a `p` tag (Jem Mawson)
* `AuthChallenge` and `SubscriptionClosed` relay messages, for NIP-42 `AUTH` and NIP-01 `CLOSED`, and `ClientMessageType.AUTH` (Jem Mawson)
* `CommandResult.prefix` and `SubscriptionClosed.prefix` parse the machine-readable prefix of the relay's reason, such as `auth-required` or `rate-limited` (Jem Mawson)
* `Filter.tags` filters on any single-letter tag (`#h`, `#d`, `#P`), serialised as `#x`. A key clashing with a set `eTags`, `pTags` or `tTags` throws `IllegalArgumentException` (Jem Mawson)
* `RelayAuth` signs and verifies NIP-42 kind 22242 events. `RelayAuth.verify` checks the kind, the `relay` and `challenge` tags, the id, the signature, and that the event was created within 10 minutes of now (Jem Mawson)
* `AuthResponse` is the client's NIP-42 `["AUTH", event]` message (Jem Mawson)
* `RelayAuthenticator` answers a relay's challenge with a signed event, or `null` to decline. `RelayAuthenticator.of(secKey)` signs every challenge with one key (Jem Mawson)
* `RelayClient` answers NIP-42 `AUTH` challenges when given an `authenticator`, signing for `authRelayUrl` (default `url`), and holds new subscriptions until the relay accepts the answer. After an `auth-required` close it answers again and resubscribes, once per subscription. `authState` reports progress; `upgradeRequest` adds websocket upgrade headers such as `Host`. Without an `authenticator`, nothing changes. `RelayClient`'s and `RelayListener`'s constructors change, so recompile callers (Jem Mawson)
* `Filter.until` requests only events up to a time. `Filter`'s constructor and `copy` gain `until` and `tags` last, so recompile callers (Jem Mawson)
* `PubKey.isValidNpub` returns `true` only for a canonical npub: the `npub` prefix, a 32-byte key, a bech32 (not bech32m) checksum and all lowercase. It never throws (Jem Mawson)
* `OwnerAttestation` in `nostr-sdk-buzz` creates and verifies NIP-OA `auth` tags, and gives the hash to sign for a key held elsewhere. It does not check an event against a tag's conditions (Jem Mawson)
* `RelayTag` and `ChallengeTag`, for NIP-42. An exhaustive `when` over `Tag` needs both (Jem Mawson)

### Changed
* Built with Kotlin 2.4, so callers need Kotlin 2.3 or later. `EventContent.sign` and `EventContent.asZapRequest` are now JVM default methods (Jem Mawson)
* `nostr-sdk-test` depends on Kotest 6.2.7, so its `Arb` generators need Kotest 6 (Jem Mawson)
* Depends on kotlinx-coroutines 1.11.0 and Guava 33.7.2 (Jem Mawson)
* `PubKey.parse`, and so `Key.parse` for an npub, throws `IllegalArgumentException` for a key that is not 32 bytes or has a bech32m checksum. It used to accept both (Jem Mawson)
* `arbEvent`, `arbTag`, `arbRelayMessage` and `arbFilter` in `nostr-sdk-test` generate more variants (Jem Mawson)
* kotlin-logging prints a startup line to stdout (Jem Mawson)

### Removed
* `RelayClient.logger` and `RelayListener.logger`, which exposed the logging library's `KLogger` type. Nostrino now logs through `io.github.oshai:kotlin-logging-jvm` (Jem Mawson)

### Fixed
* `Bech32Serde` checksum-failure messages no longer include the input, so a malformed `nsec` doesn't reach logs (Jem Mawson)
* `BuzzClient.post` quotes at most 1 KiB of the relay's response when it does not acknowledge a post (Jem Mawson)
* `RelayClient` no longer drops its connection when a relay sends `AUTH`, `CLOSED` or a message type Nostrino does not know. Unknown types are logged and skipped (Jem Mawson)
* `Event.validSignature` returns `false`, rather than throwing, for a malformed signature or public key (Jem Mawson)

## [0.0.12] - 2026-11-30

### Added
* `BuzzClient` takes a NIP-OA `authTag`, sent as `x-auth-tag`, so a relay with closed membership admits a non-member key on a member's behalf. Its constructor's binary signature changes, so recompile callers. It throws `IllegalArgumentException` for a tag that is not a NIP-OA `auth` tag by another key, or not a valid HTTP header value (Jem Mawson)

### Changed
* When the relay refuses a `BuzzClient` post, the `IOException` message carries the relay's reason (Jem Mawson)

## [0.0.11] - 2026-11-23

### Fixed
* `SecKeyGenerator` draws keys uniformly from the whole secp256k1 key space. It used to discard every key whose hex began with `a`–`f`, and could return zero (Jem Mawson)

## [0.0.10] - 2026-11-18

### Fixed
* `Bech32Serde` decoding rejects characters outside the bech32 alphabet with `IllegalArgumentException`, instead of throwing `ArrayIndexOutOfBoundsException` or decoding them as another character (Jem Mawson)

## [0.0.9] - 2026-11-17

### Changed
* Schnorr signatures now use fresh BIP-340 auxiliary randomness, hardening signing against side-channel attacks. Signatures are no longer deterministic (Jem Mawson)

## [0.0.8] - 2026-11-16

### Added
* NIP-29 group chat messages (`GroupChatMessage`, kind 9) and NIP-98 HTTP authorization (`HttpAuth`, kind 27235) (Jem Mawson)
* `EventContent.sign` at a given instant, so retries re-send the same event (Jem Mawson)
* `BuzzClient` and `BuzzChannel`, for posting messages to a [Buzz](https://github.com/block/buzz) channel, in the new `nostr-sdk-buzz` artifact (Jem Mawson)
* `Event.sign`, for events of any kind with raw tags, and `Event.validId` (Jem Mawson)

### Fixed
* Event ids of content containing U+2028 or U+2029 now match the NIP-01 serialization that relays verify (Jem Mawson)

## [0.0.7] - 2026-07-31

### Added
* NIP-44 Versioned Encrypted Direct Messages with ChaCha20 and HMAC-SHA256 (Jem Mawson)
* Kotlin Multiplatform support: JVM, iOS (x64, arm64, simulator arm64) and Linux x64 targets (Jose Mateo)
* Multiplatform `PubKey`, `SecKey` and `SecKeyGenerator` (Jose Mateo)
* Relay messages and connection state exposed as flows on `RelayClient` (Jose Mateo)
* Random subscription IDs used by default in `Relay` (Jem Mawson)

### Changed
* JVM target raised to 11 (Jem Mawson)
* JSON adapters restructured into a protocol/serde layer; relay message types now use enums instead of string literals (Jem Mawson)


## [0.0.6] - 2023-07-26

### Added
* Support for Zap receipts as part of NIP-57 (Jose Mateo)
* Support for serializing and deserializing events (Jose Mateo)


## [0.0.5] - 2023-05-21

### Added
* Support for Zap requests as part of NIP-57 (Hugo Müller-Downing)
* Support for event deletion request events (Jem Mawson)
* Release nostr-sdk-test package, which provides kotest-property Arb(itrary) builders for testing applications using nostr-sdk  (Jem Mawson) 


## [0.0.4] - 2023-05-18

### Added
* Ability to filter notes by hashtag (Jose Mateo)
* Event signature validation  (Jem Mawson)
* Tag type, replacing raw string usage  (Jem Mawson)


## [0.0.3] - 2023-04-12

### Added
* NIP-25 Reactions  (Jem Mawson)

### Fixed
* Better maven artifact name  (Jem Mawson) 


## [0.0.2] - 2023-03-25

### Added
* Initial release with support for NIPs 1, 4, 15, 19 & 20 + a rudimentary client.  (Jem Mawson)



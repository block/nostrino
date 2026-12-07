/*
 * Copyright (c) 2026 Block, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.cash.nostrino.model

import app.cash.nostrino.ArbPrimitive.arbInstantSeconds
import app.cash.nostrino.ArbPrimitive.arbVanillaString
import app.cash.nostrino.client.RelayAuthenticator
import app.cash.nostrino.crypto.ArbKeys.arbSecKey
import app.cash.nostrino.model.ArbTags.arbChallengeTag
import app.cash.nostrino.model.ArbTags.arbRelayTag
import app.cash.nostrino.protocol.serde.NostrJson.moshi
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.filter
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.next
import io.kotest.property.checkAll
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import java.time.Instant

class RelayAuthTest : StringSpec({

  val arbRelayUrl = arbRelayTag.map { it.url }
  val arbChallenge = arbChallengeTag.map { it.challenge }

  "signs a kind 22242 event that verifies for its relay and challenge" {
    checkAll(arbSecKey, arbRelayUrl, arbChallenge, arbInstantSeconds) { sec, relay, challenge, at ->
      val event = RelayAuth.sign(sec, relay, challenge, at)
      event.kind shouldBe 22242
      event.pubKey shouldBe sec.pubKey.key
      event.createdAt shouldBe at
      event.tags shouldBe listOf(listOf("relay", relay), listOf("challenge", challenge))
      event.content shouldBe ""
      event.content() shouldBe RelayAuth(relay, challenge)
      RelayAuth.verify(event, relay, challenge, at) shouldBe true
    }
  }

  "verifies an event created up to 10 minutes either side of now" {
    val relay = arbRelayUrl.next()
    val challenge = arbChallenge.next()
    val event = RelayAuth.sign(arbSecKey.next(), relay, challenge, arbInstantSeconds.next())
    listOf(event.createdAt.minusSeconds(600), event.createdAt.plusSeconds(600)).forEach { now ->
      RelayAuth.verify(event, relay, challenge, now) shouldBe true
    }
  }

  "rejects an event created more than 10 minutes either side of now" {
    val relay = arbRelayUrl.next()
    val challenge = arbChallenge.next()
    val event = RelayAuth.sign(arbSecKey.next(), relay, challenge, arbInstantSeconds.next())
    listOf(event.createdAt.minusSeconds(601), event.createdAt.plusSeconds(601)).forEach { now ->
      RelayAuth.verify(event, relay, challenge, now) shouldBe false
    }
  }

  "rejects an event of another kind" {
    checkAll(
      arbSecKey,
      arbRelayUrl,
      arbChallenge,
      Arb.int(0..65535).filter { it != 22242 },
    ) { sec, relay, challenge, kind ->
      val at = Instant.now()
      val event = Event.sign(sec, kind, RelayAuth(relay, challenge).tags.map { it.toJsonList() }, "", at)
      RelayAuth.verify(event, relay, challenge, at) shouldBe false
    }
  }

  "rejects an event for another relay" {
    checkAll(arbSecKey, arbRelayUrl, arbRelayUrl, arbChallenge) { sec, relay, other, challenge ->
      val event = RelayAuth.sign(sec, relay, challenge)
      RelayAuth.verify(event, other, challenge) shouldBe (relay == other)
    }
  }

  "rejects an event for another challenge" {
    checkAll(arbSecKey, arbRelayUrl, arbChallenge, arbChallenge) { sec, relay, challenge, other ->
      val event = RelayAuth.sign(sec, relay, challenge)
      RelayAuth.verify(event, relay, other) shouldBe (challenge == other)
    }
  }

  "rejects an event that also names another relay or challenge" {
    val sec = arbSecKey.next()
    val relay = arbRelayUrl.next()
    val challenge = arbChallenge.next()
    val tags = RelayAuth(relay, challenge).tags.map { it.toJsonList() }
    listOf(listOf("relay", "wss://other.example"), listOf("challenge", "other")).forEach { extra ->
      RelayAuth.verify(Event.sign(sec, RelayAuth.kind, tags + listOf(extra), ""), relay, challenge) shouldBe false
    }
  }

  "rejects an event without a relay or challenge tag" {
    val sec = arbSecKey.next()
    val auth = RelayAuth(arbRelayUrl.next(), arbChallenge.next())
    auth.tags.map { it.toJsonList() }.forEach { missing ->
      val tags = auth.tags.map { it.toJsonList() } - listOf(missing)
      RelayAuth.verify(Event.sign(sec, RelayAuth.kind, tags, ""), auth.relay, auth.challenge) shouldBe false
    }
  }

  "rejects an event signed by another key" {
    checkAll(arbSecKey, arbSecKey, arbRelayUrl, arbChallenge) { sec, other, relay, challenge ->
      val event = RelayAuth.sign(sec, relay, challenge)
      val forged = event.copy(sig = RelayAuth.sign(other, relay, challenge, event.createdAt).sig)
      RelayAuth.verify(forged, relay, challenge) shouldBe false
    }
  }

  "rejects an event whose fields no longer match its id" {
    val relay = arbRelayUrl.next()
    val challenge = arbChallenge.next()
    val event = RelayAuth.sign(arbSecKey.next(), relay, challenge)
    RelayAuth.verify(event.copy(createdAt = event.createdAt.plusSeconds(1)), relay, challenge) shouldBe false
  }

  "rejects an event whose signature is not 64 bytes" {
    val relay = arbRelayUrl.next()
    val challenge = arbChallenge.next()
    val event = RelayAuth.sign(arbSecKey.next(), relay, challenge)
    RelayAuth.verify(event.copy(sig = event.sig.substring(0, 63)), relay, challenge) shouldBe false
  }

  "rejects an event whose pubkey is not 32 bytes on the curve" {
    val relay = arbRelayUrl.next()
    val challenge = arbVanillaString.next()
    val event = RelayAuth.sign(arbSecKey.next(), relay, challenge)
    listOf(ByteString.of(*ByteArray(32)), event.pubKey.substring(0, 31)).forEach { pubKey ->
      val preimage = moshi.adapter(List::class.java)
        .toJson(listOf(0, pubKey.hex(), event.createdAt.epochSecond, event.kind, event.tags, event.content))
      val forged = event.copy(id = preimage.encodeUtf8().sha256(), pubKey = pubKey)
      forged.validId shouldBe true
      RelayAuth.verify(forged, relay, challenge) shouldBe false
    }
  }

  "an authenticator for a key answers each challenge with an event that key signed" {
    checkAll(arbSecKey, arbRelayUrl, arbChallenge) { sec, relay, challenge ->
      val event = RelayAuthenticator.of(sec).respond(relay, challenge)!!
      event.pubKey shouldBe sec.pubKey.key
      RelayAuth.verify(event, relay, challenge) shouldBe true
    }
  }
})

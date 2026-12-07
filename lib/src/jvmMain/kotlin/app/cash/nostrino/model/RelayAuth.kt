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

import app.cash.nostrino.crypto.SecKey
import java.time.Duration
import java.time.Instant

/**
 * Authentication of a client to the relay at [relay], answering its [challenge]. Event kind 22242, as defined in
 * [nip-42](https://github.com/nostr-protocol/nips/blob/master/42.md).
 */
data class RelayAuth(
  val relay: String,
  val challenge: String,
  override val tags: List<Tag> = listOf(RelayTag(relay), ChallengeTag(challenge)),
) : EventContent {

  override val kind: Int = Companion.kind

  override fun toJsonString(): String = ""

  companion object {
    const val kind = 22242

    private val window = Duration.ofMinutes(10)

    /** Sign an answer to [challenge] from the relay at [relayUrl], as created at [at]. */
    fun sign(
      secKey: SecKey,
      relayUrl: String,
      challenge: String,
      at: Instant = Instant.now(),
    ): Event = RelayAuth(relayUrl, challenge).sign(secKey, at)

    /**
     * `true` if [event] is a validly signed [RelayAuth] for exactly [relayUrl] and [challenge], created within 10
     * minutes of [now]. The authenticated key is the event's `pubKey`.
     */
    fun verify(
      event: Event,
      relayUrl: String,
      challenge: String,
      now: Instant = Instant.now(),
    ): Boolean =
      event.kind == kind &&
        event.tagValues("relay") == listOf(relayUrl) &&
        event.tagValues("challenge") == listOf(challenge) &&
        Duration.between(event.createdAt, now).abs() <= window &&
        event.validId &&
        event.validSignature

    private fun Event.tagValues(name: String) = tags.filter { it.firstOrNull() == name }.map { it.getOrNull(1) }
  }
}

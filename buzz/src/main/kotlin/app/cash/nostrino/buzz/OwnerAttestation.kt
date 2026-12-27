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

package app.cash.nostrino.buzz

import app.cash.nostrino.crypto.PubKey
import app.cash.nostrino.crypto.SchnorrSigner
import app.cash.nostrino.crypto.SecKey
import app.cash.nostrino.protocol.serde.NostrJson.moshi
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonDataException
import fr.acinq.secp256k1.Secp256k1Exception
import okio.ByteString
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.encodeUtf8
import java.io.IOException

/**
 * A [NIP-OA](https://github.com/block/buzz/blob/main/docs/nips/NIP-OA.md) owner attestation: [owner]'s signature
 * authorising an agent key to publish events subject to [conditions]. Holding one means it was signed by [create] or
 * checked by [verify].
 *
 * [conditions] is empty, or clauses `kind=<n>`, `created_at<<t>` and `created_at><t>` joined by `&`. This class checks
 * their syntax but does not evaluate them against an event. A caller that ignores [conditions] would accept an
 * attestation restricted to some events as covering all of them.
 */
class OwnerAttestation private constructor(
  val owner: PubKey,
  val conditions: String,
  private val signature: ByteString,
) {

  /** The `auth` tag as compact JSON: `["auth","<owner hex>","<conditions>","<signature hex>"]`. */
  fun toJson(): String = tagAdapter.toJson(listOf(LABEL, owner.hex(), conditions, signature.hex()))

  companion object {
    private const val LABEL = "auth"
    private const val KEY_BYTES = 32
    private const val SIGNATURE_BYTES = 64
    private const val MAX_DIGITS = 10
    private val clauseMaxima = mapOf(
      "kind=" to 65_535L,
      "created_at<" to 4_294_967_295L,
      "created_at>" to 4_294_967_295L,
    )
    private val tagAdapter: JsonAdapter<List<*>> = moshi.adapter(List::class.java)

    /**
     * [owner]'s attestation that [agent] may publish events meeting [conditions]. Throws [IllegalArgumentException] if
     * [agent] is not a 32-byte key or is [owner]'s own, or if [conditions] is malformed.
     */
    fun create(owner: SecKey, agent: PubKey, conditions: String = ""): OwnerAttestation {
      val hash = signingHash(agent, conditions)
      require(owner.pubKey != agent) { "An owner cannot attest its own key." }
      return OwnerAttestation(owner.pubKey, conditions, owner.sign(hash))
    }

    /**
     * The attestation in [tag], an `auth` tag as JSON, if it is well formed, its owner is not [agent], and its owner
     * signed it for [agent]. Otherwise `null`. Never throws. Its [conditions] are well formed, but whether an event
     * meets them is left to the caller.
     */
    fun verify(tag: String, agent: PubKey): OwnerAttestation? =
      parse(tag)?.takeIf { agent.key.size == KEY_BYTES && it.owner != agent && it.isSignedFor(agent) }

    /**
     * The hash an owner signs to attest [agent] under [conditions]: SHA-256 of
     * `nostr:agent-auth:<agent hex>:<conditions>`. For signing with a key that is not a [SecKey]. Throws
     * [IllegalArgumentException] if [agent] is not a 32-byte key or [conditions] is malformed.
     */
    fun signingHash(agent: PubKey, conditions: String = ""): ByteString {
      require(agent.key.size == KEY_BYTES) { "An agent key must be $KEY_BYTES bytes." }
      require(isWellFormed(conditions)) { "NIP-OA conditions must be empty or valid clauses joined by '&'." }
      return hashOf(agent, conditions)
    }

    private fun hashOf(agent: PubKey, conditions: String): ByteString =
      "nostr:agent-auth:${agent.hex()}:$conditions".encodeUtf8().sha256()

    private fun parse(tag: String): OwnerAttestation? {
      val elements = try {
        tagAdapter.fromJson(tag)
      } catch (_: IOException) {
        null
      } catch (_: JsonDataException) {
        null
      }
      return elements?.filterIsInstance<String>()
        ?.takeIf { strings ->
          elements.size == 4 &&
            strings.size == 4 &&
            strings[0] == LABEL &&
            strings[1].isLowercaseHex(KEY_BYTES) &&
            isWellFormed(strings[2]) &&
            strings[3].isLowercaseHex(SIGNATURE_BYTES)
        }
        ?.let { (_, owner, conditions, signature) ->
          OwnerAttestation(PubKey(owner.decodeHex()), conditions, signature.decodeHex())
        }
    }

    private fun OwnerAttestation.isSignedFor(agent: PubKey): Boolean =
      try {
        SchnorrSigner.verify(signature.toByteArray(), hashOf(agent, conditions).toByteArray(), owner.key.toByteArray())
      } catch (_: Secp256k1Exception) {
        false
      }

    private fun isWellFormed(conditions: String): Boolean =
      conditions.isEmpty() || conditions.splitToSequence('&').all(::isClause)

    private fun isClause(clause: String): Boolean =
      clauseMaxima.any { (prefix, max) -> clause.startsWith(prefix) && isCanonical(clause.removePrefix(prefix), max) }

    private fun isCanonical(number: String, max: Long): Boolean =
      number.length in 1..MAX_DIGITS &&
        number.all { it in '0'..'9' } &&
        (number == "0" || number[0] != '0') &&
        number.toLong() <= max

    private fun String.isLowercaseHex(bytes: Int): Boolean =
      length == bytes * 2 && all { it in '0'..'9' || it in 'a'..'f' }
  }
}

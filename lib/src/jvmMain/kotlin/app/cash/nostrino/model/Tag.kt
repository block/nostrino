/*
 * Copyright (c) 2023 Block, Inc.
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
 *
 */

package app.cash.nostrino.model

import app.cash.nostrino.crypto.PubKey
import okio.ByteString
import okio.ByteString.Companion.decodeHex

sealed interface Tag {
  fun toJsonList(): List<String>

  companion object {
    fun parseRaw(strings: List<String>): Tag {
      require(strings.size >= 2) { "Invalid tag format: $strings" }
      val (tag, value) = strings
      val values = strings.drop(1)
      return when (tag) {
        "e" -> EventTag(value.decodeHex())
        "p" -> PubKeyTag(PubKey(value.decodeHex()))
        "t" -> HashTag(value)
        "amount" -> AmountTag(value.toLong())
        "lnurl" -> LnUrlTag(value)
        "relays" -> RelaysTag(values)
        "bolt11" -> Bolt11Tag(value)
        "preimage" -> PreimageTag(value.decodeHex())
        "h" -> GroupTag(value)
        "u" -> UrlTag(value)
        "method" -> MethodTag(value)
        "payload" -> PayloadTag(value.decodeHex())
        "nonce" -> NonceTag(value)
        "relay" -> RelayTag(value)
        "challenge" -> ChallengeTag(value)
        "description" -> {
          val event = Event.fromJson(value)
          require(event != null) { "Invalid tag format: $strings" }

          ZapReceiptDescriptionTag(event)
        }

        else -> throw IllegalArgumentException("Invalid tag format: $strings")
      }
    }
  }
}

data class EventTag(val eventId: ByteString) : Tag {
  override fun toJsonList() = listOf("e", eventId.hex())
}

data class PubKeyTag(val pubKey: PubKey) : Tag {
  override fun toJsonList() = listOf("p", pubKey.hex())
}

data class HashTag(val label: String) : Tag {
  override fun toJsonList() = listOf("t", label)
}

data class RelaysTag(val relays: List<String>) : Tag {
  override fun toJsonList() = listOf("relays") + relays
}

data class AmountTag(val amount: Long) : Tag {
  override fun toJsonList() = listOf("amount", amount.toString())
}

data class LnUrlTag(val lnurl: String) : Tag {
  override fun toJsonList() = listOf("lnurl", lnurl)
}

data class Bolt11Tag(val bolt11: String) : Tag {
  override fun toJsonList() = listOf("bolt11", bolt11)
}

data class PreimageTag(val preimage: ByteString) : Tag {
  override fun toJsonList() = listOf("preimage", preimage.hex())
}

/** The relay-based group an event belongs to, as defined in nip-29. */
data class GroupTag(val groupId: String) : Tag {
  override fun toJsonList() = listOf("h", groupId)
}

/** The absolute URL of the HTTP request an [HttpAuth] authorizes, as defined in nip-98. */
data class UrlTag(val url: String) : Tag {
  override fun toJsonList() = listOf("u", url)
}

/** The method of the HTTP request an [HttpAuth] authorizes, as defined in nip-98. */
data class MethodTag(val method: String) : Tag {
  override fun toJsonList() = listOf("method", method)
}

/** The SHA-256 hash of the body of the HTTP request an [HttpAuth] authorizes, as defined in nip-98. */
data class PayloadTag(val sha256: ByteString) : Tag {
  override fun toJsonList() = listOf("payload", sha256.hex())
}

/** A value that makes an otherwise identical event distinct. */
data class NonceTag(val nonce: String) : Tag {
  override fun toJsonList() = listOf("nonce", nonce)
}

/** The URL of the relay a [RelayAuth] authenticates to, as defined in nip-42. */
data class RelayTag(val url: String) : Tag {
  override fun toJsonList() = listOf("relay", url)
}

/** The relay's challenge a [RelayAuth] answers, as defined in nip-42. */
data class ChallengeTag(val challenge: String) : Tag {
  override fun toJsonList() = listOf("challenge", challenge)
}

data class ZapReceiptDescriptionTag(val description: Event) : Tag {
  override fun toJsonList(): List<String> = listOf(
    "description", description.toJson(),
  )
}

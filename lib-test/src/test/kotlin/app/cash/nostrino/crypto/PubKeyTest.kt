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
 */

package app.cash.nostrino.crypto

import app.cash.nostrino.crypto.ArbKeys.arbSecKey
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.property.Arb
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.pattern
import io.kotest.property.checkAll
import okio.ByteString.Companion.toByteString

class PubKeyTest : StringSpec({

  "shows value as hex in toString" {
    checkAll(arbPubKey) { pub ->
      pub.toString() shouldMatch "PubKey\\(key=[a-z0-9]{64}\\)"
    }
  }

  "can always be converted to nip-19 bech32 encoded public key" {
    checkAll(arbPubKey) { pub ->
      pub.npub shouldMatch "npub1[qpzry9x8gf2tvdw0s3jn54khce6mua7l]{58}"
    }
  }

  "can always be restored from nip-19 bech32 encoded public key" {
    checkAll(arbPubKey) { pub ->
      PubKey.parse(pub.npub) shouldBe pub
    }
  }

  "will refuse to convert any other kind of bech32 encoded string" {
    checkAll(Arb.pattern("[A-Za-z0-9]{4,12}")) { text ->
      val encoding = text.take(3).lowercase()
      val encoded = Bech32Serde.encodeBytes(encoding, text.toByteArray().toByteString(), Bech32Serde.Encoding.Bech32)
      shouldThrow<IllegalArgumentException> { PubKey.parse(encoded) }
        .message shouldBe "Unsupported encoding hrp=$encoding"
    }
  }

  "will render a short form being head 8 (after npub1) & tail 8 with colon between" {
    checkAll(arbPubKey) { pub ->
      pub.shortForm shouldBe pub.npub.drop(5).take(8) + ":" + pub.npub.takeLast(8)
    }
  }

  "hex form should be the hex form of the key (its a shortcut)" {
    checkAll(arbPubKey) { pub ->
      pub.hex() shouldBe pub.key.hex()
    }
  }
}) {
  companion object {
    val arbPubKey = arbSecKey.map { it.pubKey }
  }
}

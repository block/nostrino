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

import app.cash.nostrino.crypto.ArbKeys.arbPubKey
import app.cash.nostrino.crypto.ArbKeys.arbSecKey
import app.cash.nostrino.crypto.PubKey
import app.cash.nostrino.crypto.SchnorrSigner
import app.cash.nostrino.crypto.SecKey
import com.squareup.moshi.Moshi
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.beNull
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.property.arbitrary.next
import okio.ByteString
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.encodeUtf8

class OwnerAttestationTest : StringSpec({

  "the signing hash is the spec's sha256 of the preimage" {
    OwnerAttestation.signingHash(vectorAgent, vectorConditions) shouldBe vectorHash
  }

  "the spec's tag verifies" {
    val attestation = OwnerAttestation.verify(vectorTag, vectorAgent).shouldNotBeNull()

    attestation.owner shouldBe vectorOwner.pubKey
    attestation.conditions shouldBe vectorConditions
  }

  "a verified tag's json is the spec's tag bytes" {
    OwnerAttestation.verify(vectorTag, vectorAgent).shouldNotBeNull().toJson().encodeUtf8() shouldBe vectorTagBytes
  }

  "a created tag verifies for its agent" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()

    val created = OwnerAttestation.create(owner, agent, vectorConditions)
    val verified = OwnerAttestation.verify(created.toJson(), agent).shouldNotBeNull()

    created.owner shouldBe owner.pubKey
    verified.owner shouldBe owner.pubKey
    verified.conditions shouldBe vectorConditions
    verified.toJson() shouldBe created.toJson()
  }

  "a created tag without conditions verifies with empty conditions" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()

    val verified = OwnerAttestation.verify(OwnerAttestation.create(owner, agent).toJson(), agent).shouldNotBeNull()

    verified.conditions shouldBe ""
  }

  "a created tag is the four-element auth tag signed over the signing hash" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()

    val elements = canonical.fromJson(OwnerAttestation.create(owner, agent, "kind=9").toJson()).shouldNotBeNull()

    elements.size shouldBe 4
    elements.take(3) shouldBe listOf("auth", owner.pubKey.hex(), "kind=9")
    val sig = (elements[3] as String).decodeHex()
    signedBy(owner.pubKey, sig, OwnerAttestation.signingHash(agent, "kind=9")) shouldBe true
  }

  "a tag that is not a four-string auth tag does not verify" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()
    val sig = signature(owner, agent, "")
    listOf(
      tag("auth", owner.pubKey.hex(), ""),
      tag("auth", owner.pubKey.hex(), "", sig.hex(), ""),
      tag("auth", owner.pubKey.hex(), "", sig.hex(), 0),
      tag("auth", owner.pubKey.hex(), "", sig.hex(), null),
      tag("auth", owner.pubKey.hex(), null, sig.hex()),
      tag("auth", owner.pubKey.hex(), 0, sig.hex()),
      tag("auth", owner.pubKey.hex(), "", null),
      tag("auth", owner.pubKey.hex(), "", 0),
      tag("Auth", owner.pubKey.hex(), "", sig.hex()),
      tag("delegation", owner.pubKey.hex(), "", sig.hex()),
    ).forEach { OwnerAttestation.verify(it, agent) should beNull() }
  }

  "a tag whose owner or signature is not lowercase hex of the right length does not verify" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()
    val ownerHex = owner.pubKey.hex()
    val sig = signature(owner, agent, "").hex()
    listOf(
      tag("auth", ownerHex.uppercase(), "", sig),
      tag("auth", ownerHex, "", sig.uppercase()),
      tag("auth", ownerHex.dropLast(2), "", sig),
      tag("auth", ownerHex + "00", "", sig),
      tag("auth", ownerHex, "", sig.dropLast(2)),
      tag("auth", ownerHex, "", sig + "00"),
      tag("auth", ownerHex, "", sig.dropLast(1)),
      tag("auth", "0x" + ownerHex.drop(2), "", sig),
    ).forEach { OwnerAttestation.verify(it, agent) should beNull() }
  }

  "a tag whose owner is the agent does not verify" {
    val agent = arbSecKey.next()

    OwnerAttestation.verify(tag("auth", agent.pubKey.hex(), "", signature(agent, agent.pubKey, "").hex()), agent.pubKey)
      .shouldBeNull()
  }

  "a tag whose owner is not on the curve does not verify" {
    val agent = arbPubKey.next()
    val sig = signature(arbSecKey.next(), agent, "")
    listOf(offCurveOwner, "f".repeat(64)).forEach { owner ->
      OwnerAttestation.verify(tag("auth", owner, "", sig.hex()), agent) should beNull()
    }
  }

  "a tag with a bad signature does not verify" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()
    val sig = signature(owner, agent, "kind=1").toByteArray().also { it[10] = (it[10].toInt() xor 1).toByte() }

    OwnerAttestation.verify(tag("auth", owner.pubKey.hex(), "kind=1", ByteString.of(*sig).hex()), agent)
      .shouldBeNull()
  }

  "a valid tag does not verify for another agent" {
    val agent = arbPubKey.next()
    val created = OwnerAttestation.create(arbSecKey.next(), agent)

    OwnerAttestation.verify(created.toJson(), arbPubKey.next()).shouldBeNull()
  }

  "a valid tag with its conditions changed does not verify" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()

    OwnerAttestation.verify(tag("auth", owner.pubKey.hex(), "kind=2", signature(owner, agent, "kind=1").hex()), agent)
      .shouldBeNull()
  }

  "a tag signed for an agent key that is not 32 bytes does not verify" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()
    listOf(agent.key.substring(1), ByteString.of(*(agent.key.toByteArray() + 0))).map(::PubKey).forEach { wrongSize ->
      val signed = tag("auth", owner.pubKey.hex(), "", signature(owner, wrongSize, "").hex())
      OwnerAttestation.verify(signed, wrongSize) should beNull()
    }
  }

  "input that is not a single json array does not verify" {
    val agent = arbPubKey.next()
    val valid = OwnerAttestation.create(arbSecKey.next(), agent).toJson()
    listOf(
      "",
      "not json",
      "\"auth\"",
      """{"auth":"x"}""",
      "$valid[]",
      "$valid x",
      "[$valid]",
      "[".repeat(100_000) + "]".repeat(100_000),
    ).forEach { OwnerAttestation.verify(it, agent) should beNull() }
  }

  "a tag correctly signed over malformed conditions does not verify" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()
    malformedConditions.forEach { conditions ->
      val signed = tag("auth", owner.pubKey.hex(), conditions, signature(owner, agent, conditions).hex())
      OwnerAttestation.verify(signed, agent) should beNull()
    }
  }

  "creating a tag with malformed conditions throws" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()
    malformedConditions.forEach { conditions ->
      shouldThrow<IllegalArgumentException> { OwnerAttestation.create(owner, agent, conditions) }
    }
  }

  "the signing hash of malformed conditions throws" {
    val agent = arbPubKey.next()
    malformedConditions.forEach { conditions ->
      shouldThrow<IllegalArgumentException> { OwnerAttestation.signingHash(agent, conditions) }
    }
  }

  "conditions at each bound are created and verify" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()
    listOf(
      "kind=0",
      "kind=65535",
      "created_at<0",
      "created_at<4294967295",
      "created_at>0",
      "created_at>4294967295",
      "kind=0&kind=65535&created_at<4294967295&created_at>0",
    ).forEach { conditions ->
      val created = OwnerAttestation.create(owner, agent, conditions)
      OwnerAttestation.verify(created.toJson(), agent).shouldNotBeNull().conditions shouldBe conditions
    }
  }

  "creating a tag for an agent key that is not 32 bytes throws" {
    val owner = arbSecKey.next()
    val agent = arbPubKey.next()
    listOf(agent.key.substring(1), ByteString.of(*(agent.key.toByteArray() + 0))).forEach { key ->
      shouldThrow<IllegalArgumentException> { OwnerAttestation.create(owner, PubKey(key)) }
      shouldThrow<IllegalArgumentException> { OwnerAttestation.signingHash(PubKey(key)) }
    }
  }

  "creating a tag for the owner's own key throws" {
    val owner = arbSecKey.next()

    shouldThrow<IllegalArgumentException> { OwnerAttestation.create(owner, owner.pubKey) }
  }
}) {
  companion object {
    private val moshi = Moshi.Builder().build()
    private val canonical = moshi.adapter(List::class.java)

    private val vectorOwner = SecKey(ByteString.of(*ByteArray(32).also { it[31] = 1 }))
    private val vectorAgent = PubKey("c6047f9441ed7d6d3045406e95c07cd85c778e4b8cef3ca7abac09b95c709ee5".decodeHex())
    private const val vectorConditions = "kind=1&created_at<1713957000"
    private val vectorHash = "08cdecd55af4c28d3801fd69615dcf5cc04fab3bc134b38a840bf157197069a6".decodeHex()
    private const val vectorTag = "[\"auth\",\"79be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798\"," +
      "\"kind=1&created_at<1713957000\",\"8b7df2575caf0a108374f8471722b233c53f9ff827a8b0f91861966c3b9dd5cb" +
      "2e189eae9f49d72187674c2f5bd244145e10ff86c9f257ffe65a1ee5f108b369\"]"
    private val vectorTagBytes = (
      "5b2261757468222c22373962653636376566396463626261633535613036323935636538373062303730323962666364623264" +
        "6365323864393539663238313562313666383137393822" +
        "2c226b696e643d3126637265617465645f61743c31373133393537303030222c223862376466323537356361663061313038" +
        "3337346638343731373232623233336335336639666638323761386230663931383631393636633362396464356362326531" +
        "3839656165396634396437323138373637346332663562643234343134356531306666383663396632353766666536356131" +
        "6565356631303862333639225d"
      ).decodeHex()

    private const val offCurveOwner = "0000000000000000000000000000000000000000000000000000000000000005"

    private val malformedConditions = listOf(
      "kind=1&",
      "&kind=1",
      "kind=1&&kind=2",
      "&",
      "kind=01",
      "kind=00",
      "created_at<01",
      "kind=",
      "kind=65536",
      "created_at<4294967296",
      "created_at>4294967296",
      "kind=-1",
      "kind=+1",
      "kind=99999999999999999999",
      "created_at=1",
      "created_at<=1",
      "Kind=1",
      "KIND=1",
      "kind",
      "pubkey=1",
      " kind=1",
      "kind=1 ",
      "kind= 1",
      "kind=1& kind=2",
      "kind=1\n",
      "kind=\u0661",
      "kind=\uff11",
      "kind=1&".repeat(100_000),
    )

    fun tag(vararg elements: Any?): String = canonical.toJson(elements.toList())

    fun signature(owner: SecKey, agent: PubKey, conditions: String): ByteString =
      owner.sign("nostr:agent-auth:${agent.hex()}:$conditions".encodeUtf8().sha256())

    fun signedBy(owner: PubKey, sig: ByteString, hash: ByteString): Boolean =
      SchnorrSigner.verify(sig.toByteArray(), hash.toByteArray(), owner.key.toByteArray())
  }
}

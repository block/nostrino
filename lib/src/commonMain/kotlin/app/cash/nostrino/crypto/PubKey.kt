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

import okio.ByteString
import okio.ByteString.Companion.toByteString
import kotlin.jvm.JvmStatic

/**
 * Nostr public key.
 */
data class PubKey(val key: ByteString) : Key {

  /** nip-19 bech32 encoded form of this key */
  val npub by lazy {
    Bech32Serde.encodeBytes("npub", key, Bech32Serde.Encoding.Bech32)
  }

  override fun encoded(): String = npub

  override fun toString() = "PubKey(key=${key.hex()})"

  /**
   * The shortened form of this key's npub. For example,
   * `npub1sdnq9yr3kwzaauhylwty6ttnum6zgcf34s0lwcythjcew8zss8fqlm45zq` becomes `sdnq9yr3:fqlm45zq`,
   * being the first 8 (after npub1) and the last 8 with a colon between.
   */
  val shortForm: String by lazy { shortBech32Regex.replace(npub, "$1:$2") }

  override fun hex(): String = key.hex()

  companion object {
    /** Create pub key from nip-19 bech32 encoded string of a 32-byte key with a bech32 (not bech32m) checksum */
    fun parse(bech32: String): PubKey {
      val (hrp, key, encoding) = Bech32Serde.decodeBytes(bech32, false)
      require(hrp == "npub") { "Unsupported encoding hrp=$hrp" }
      require(encoding == Bech32Serde.Encoding.Bech32) { "Unsupported checksum encoding=$encoding" }
      require(key.size == 32) { "Unsupported key length=${key.size}" }
      return PubKey(key.toByteString())
    }

    /**
     * Whether [npub] is a nip-19 public key in canonical form: the `npub` prefix, a 32-byte key, a bech32 (not
     * bech32m) checksum, and all lowercase. Never throws.
     */
    @JvmStatic
    fun isValidNpub(npub: String): Boolean =
      try {
        parse(npub).npub == npub
      } catch (_: IllegalArgumentException) {
        false
      }

    // Isolate head 8 and tail 8 of an npub
    private val shortBech32Regex = Regex("npub1([a-z\\d]{8})[a-z\\d]{42}([a-z\\d]{8})")
  }
}

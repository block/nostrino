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
import app.cash.nostrino.crypto.SecKey
import okio.ByteString

class OwnerAttestation private constructor(
  val owner: PubKey,
  val conditions: String,
  private val signature: ByteString,
) {

  fun toJson(): String = TODO()

  companion object {
    fun create(owner: SecKey, agent: PubKey, conditions: String = ""): OwnerAttestation = TODO()

    fun verify(tag: String, agent: PubKey): OwnerAttestation? = TODO()

    fun signingHash(agent: PubKey, conditions: String = ""): ByteString = TODO()
  }
}

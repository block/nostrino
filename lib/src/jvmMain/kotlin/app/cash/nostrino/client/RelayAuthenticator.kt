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

package app.cash.nostrino.client

import app.cash.nostrino.crypto.SecKey
import app.cash.nostrino.model.Event
import app.cash.nostrino.model.RelayAuth

/** Answers a relay's NIP-42 challenge with a signed [RelayAuth] event, or `null` to decline. */
fun interface RelayAuthenticator {
  fun respond(relayUrl: String, challenge: String): Event?

  companion object {
    /** Answers every challenge by signing with [secKey]. */
    fun of(secKey: SecKey): RelayAuthenticator = RelayAuthenticator { relayUrl, challenge ->
      RelayAuth.sign(secKey, relayUrl, challenge)
    }
  }
}

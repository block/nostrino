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

/** How far a [RelayClient] has got with the relay's NIP-42 authentication. */
sealed interface AuthState {

  /** No answer is outstanding: the relay has not challenged, there is no authenticator, or it declined. */
  data object Unauthenticated : AuthState

  /** A challenge is being answered. New subscriptions wait for the relay's `OK`. */
  data object Authenticating : AuthState

  /** The relay accepted the answer. */
  data object Authenticated : AuthState

  /** The relay refused the answer with [message]. New subscriptions keep waiting. */
  data class Failed(val message: String?) : AuthState
}

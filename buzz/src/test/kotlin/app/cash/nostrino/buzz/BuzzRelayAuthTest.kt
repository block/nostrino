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

import app.cash.nostrino.client.AuthState
import app.cash.nostrino.client.RelayAuthenticator
import app.cash.nostrino.client.RelayClient
import app.cash.nostrino.crypto.ArbKeys.arbSecKey
import app.cash.nostrino.message.relay.EndOfStoredEvents
import app.cash.nostrino.message.relay.SubscriptionClosed
import app.cash.nostrino.model.Filter
import app.cash.nostrino.model.RelayAuth
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.arbitrary.next
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

class BuzzRelayAuthTest : StringSpec({

  "authenticates again when the relay closes a subscription as auth-required, then subscribes again"
    .config(timeout = 10.seconds) {
      val sec = arbSecKey.next()
      val answers = AtomicInteger()
      val declineFirst = RelayAuthenticator { relayUrl, challenge ->
        if (answers.getAndIncrement() == 0) null else RelayAuth.sign(sec, relayUrl, challenge)
      }

      with(RelayClient("ws://localhost:7708", authenticator = declineFirst)) {
        start()
        val subscription = subscribe(Filter.userNotes(sec.pubKey))

        relayMessages
          .filter { it is SubscriptionClosed || it is EndOfStoredEvents }
          .take(2)
          .toList() shouldBe listOf(
          SubscriptionClosed(subscription.id, "auth-required: not authenticated"),
          EndOfStoredEvents(subscription.id),
        )
        answers.get() shouldBe 2
        authState.value shouldBe AuthState.Authenticated

        stop()
      }
    }

  "authenticates again only once for a subscription the relay keeps closing as auth-required"
    .config(timeout = 10.seconds) {
      val sec = arbSecKey.next()
      val answers = AtomicInteger()
      val decline = RelayAuthenticator { _, _ -> null.also { answers.incrementAndGet() } }

      with(RelayClient("ws://localhost:7708", authenticator = decline)) {
        start()
        val subscription = subscribe(Filter.userNotes(sec.pubKey))
        val closed = mutableListOf<SubscriptionClosed>()
        withTimeoutOrNull(1_000L) { relayMessages.filterIsInstance<SubscriptionClosed>().toList(closed) }

        closed shouldBe listOf(
          SubscriptionClosed(subscription.id, "auth-required: not authenticated"),
          SubscriptionClosed(subscription.id, "auth-required: not authenticated"),
        )
        answers.get() shouldBe 2

        stop()
      }
    }
})

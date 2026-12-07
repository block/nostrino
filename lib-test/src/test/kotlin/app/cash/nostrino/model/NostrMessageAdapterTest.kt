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

package app.cash.nostrino.model

import app.cash.nostrino.message.client.AuthResponse
import app.cash.nostrino.message.relay.AuthChallenge
import app.cash.nostrino.message.relay.CommandResult
import app.cash.nostrino.message.relay.EndOfStoredEvents
import app.cash.nostrino.message.relay.EventMessage
import app.cash.nostrino.message.relay.Notice
import app.cash.nostrino.message.relay.MachinePrefix
import app.cash.nostrino.message.relay.RelayMessage
import app.cash.nostrino.message.relay.SubscriptionClosed
import app.cash.nostrino.model.ArbEvent.arbAuthChallenge
import app.cash.nostrino.model.ArbEvent.arbAuthResponse
import app.cash.nostrino.model.ArbEvent.arbCommandResult
import app.cash.nostrino.model.ArbEvent.arbEndOfStoredEvents
import app.cash.nostrino.model.ArbEvent.arbEvent
import app.cash.nostrino.model.ArbEvent.arbEventMessage
import app.cash.nostrino.model.ArbEvent.arbNotice
import app.cash.nostrino.model.ArbEvent.arbRelayMessage
import app.cash.nostrino.model.ArbEvent.arbSubscriptionClosed
import app.cash.nostrino.model.ArbEvent.arbSubscriptionId
import app.cash.nostrino.model.ArbEvent.moshi
import app.cash.nostrino.model.Event
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.next
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

class NostrMessageAdapterTest : StringSpec({

  "can serde end_of_stored_events" {
    val adapter = moshi.adapter(EndOfStoredEvents::class.java)
    checkAll(arbEndOfStoredEvents) {
      val json = adapter.toJson(it)
      json shouldStartWith """["EOSE","""
      adapter.fromJson(json) shouldBe it
    }
  }

  "can serde command_result" {
    val adapter = moshi.adapter(CommandResult::class.java)
    checkAll(arbCommandResult) {
      val json = adapter.toJson(it)
      json shouldStartWith """["OK","""
      adapter.fromJson(json) shouldBe it
    }
  }

  "can serde notice" {
    val adapter = moshi.adapter(Notice::class.java)
    checkAll(arbNotice) {
      val json = adapter.toJson(it)
      json shouldStartWith """["NOTICE","""
      adapter.fromJson(json) shouldBe it
    }
  }

  "can serde auth challenges" {
    val adapter = moshi.adapter(AuthChallenge::class.java)
    checkAll(arbAuthChallenge) {
      val json = adapter.toJson(it)
      json shouldStartWith """["AUTH","""
      adapter.fromJson(json) shouldBe it
    }
  }

  "can serde auth responses" {
    val adapter = moshi.adapter(AuthResponse::class.java)
    checkAll(arbAuthResponse) {
      val json = adapter.toJson(it)
      json shouldBe """["AUTH",${it.event.toJson()}]"""
      adapter.fromJson(json) shouldBe it
    }
  }

  "can serde subscription closed" {
    val adapter = moshi.adapter(SubscriptionClosed::class.java)
    checkAll(arbSubscriptionClosed) {
      val json = adapter.toJson(it)
      json shouldStartWith """["CLOSED","${it.subscriptionId}","""
      adapter.fromJson(json) shouldBe it
    }
  }

  "skips relay messages of an unknown type" {
    val adapter = moshi.adapter(RelayMessage::class.java)
    adapter.fromJson("""["COUNT","${arbSubscriptionId.next()}",{"count":3}]""").shouldBeNull()
  }

  "parses the machine-readable prefix of OK and CLOSED messages" {
    checkAll(Arb.enum<MachinePrefix>(), Arb.string()) { prefix, reason ->
      val message = "${prefix.code}: $reason"
      CommandResult(arbCommandResult.next().eventId, false, message).prefix shouldBe prefix
      SubscriptionClosed(arbSubscriptionId.next(), message).prefix shouldBe prefix
    }
  }

  "has no machine-readable prefix for a message without a known one" {
    listOf(null, "", "no prefix here", "unknown: reason", "duplicate already have it").forEach {
      CommandResult(arbCommandResult.next().eventId, true, it).prefix.shouldBeNull()
      it?.let { message -> SubscriptionClosed(arbSubscriptionId.next(), message).prefix.shouldBeNull() }
    }
  }

  "can serde events" {
    val adapter = moshi.adapter(Event::class.java)
    checkAll(arbEvent) {
      val json = adapter.toJson(it)
      adapter.fromJson(json) shouldBe it
    }
  }

  "can serde event messages" {
    val adapter = moshi.adapter(EventMessage::class.java)
    checkAll(arbEventMessage) {
      val json = adapter.toJson(it)
      json shouldStartWith """["EVENT","${it.subscriptionId}","""
      adapter.fromJson(json) shouldBe it
    }
  }

  "can serde any relay message" {
    val adapter = moshi.adapter(RelayMessage::class.java)
    checkAll(arbRelayMessage) {
      adapter.fromJson(adapter.toJson(it)) shouldBe it
    }
  }
})

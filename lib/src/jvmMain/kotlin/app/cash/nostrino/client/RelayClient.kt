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

package app.cash.nostrino.client

import app.cash.nostrino.client.ConnectionState.Connected
import app.cash.nostrino.client.ConnectionState.Connecting
import app.cash.nostrino.client.ConnectionState.Disconnected
import app.cash.nostrino.client.ConnectionState.Disconnecting
import app.cash.nostrino.client.ConnectionState.Failing
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import app.cash.nostrino.protocol.serde.ClientMessageType
import app.cash.nostrino.protocol.serde.NostrJson.moshi
import app.cash.nostrino.message.client.AuthResponse
import app.cash.nostrino.message.relay.AuthChallenge
import app.cash.nostrino.message.relay.CommandResult
import app.cash.nostrino.message.relay.EventMessage
import app.cash.nostrino.message.relay.MachinePrefix
import app.cash.nostrino.message.relay.RelayMessage
import app.cash.nostrino.message.relay.SubscriptionClosed
import app.cash.nostrino.model.Event
import app.cash.nostrino.model.Filter
import mu.KotlinLogging
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okio.ByteString
import java.util.Collections
import java.util.concurrent.TimeUnit

/**
 * Provides comms to and from a single relay.
 *
 * With an [authenticator], the client answers the relay's NIP-42 `AUTH` challenges, signing for [authRelayUrl], and
 * holds new subscriptions until the relay accepts the answer. When the relay closes a subscription as `auth-required`,
 * the client answers the latest challenge again and resubscribes, once per subscription. [upgradeRequest] adds to the
 * websocket upgrade request, such as a `Host` header when [url] is an internal address for a public relay.
 *
 * Whoever answers at [url] receives an answer that authenticates at [authRelayUrl]. Set [authRelayUrl] to a different
 * relay only when the connection to [url] proves the peer is that relay, such as `wss://` with a certificate only the
 * relay holds, or a mesh that authenticates the peer.
 */
class RelayClient(
  private val url: String,
  private val client: OkHttpClient = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build(),
  private val authenticator: RelayAuthenticator? = null,
  private val authRelayUrl: String = url,
  private val upgradeRequest: Request.Builder.() -> Unit = {},
) : Relay(), ConnectionStateListener {

  private val jsonListAdapter = moshi.adapter(List::class.java)
  private val queuedMessages = MutableSharedFlow<String>(replay = 512)
  private val authResponseAdapter = moshi.adapter(AuthResponse::class.java)
  private val listener = RelayListener(url, this, ::followAuth)
  private val subscriptions: MutableMap<Subscription, Set<Filter>> = Collections.synchronizedMap(mutableMapOf())

  private var _connectionState = MutableStateFlow(Disconnected)
  val connectionState : StateFlow<ConnectionState> get() = _connectionState.asStateFlow() // TODO add tests

  private val _authState = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
  val authState: StateFlow<AuthState> get() = _authState.asStateFlow()

  private val heldSubscriptions = mutableMapOf<Subscription, Set<Filter>>()
  private val reauthenticated = mutableSetOf<Subscription>()
  private var challenge: String? = null
  private var authEventId: ByteString? = null

  private var messageSendingJob: Job? = null
  private var socket: WebSocket? = null

  override val relayMessages: Flow<RelayMessage> by lazy { listener.messages() }

  override fun start() {
    if (connectionState.value == Disconnected) {
      logger.info { "Connecting to $url" }
      socket = client.newWebSocket(upgrade(), listener)
      _connectionState.value = Connecting
    }
  }

  override fun update(newState: ConnectionState): Unit = runBlocking {
    logger.info { "$connectionState -> $newState [relay=$url]" }
    when (newState) {
      Connecting -> {}
      Connected -> startTalking()
      Failing -> restart()
      Disconnected -> connect()
      Disconnecting -> stopTalking()
    }

    _connectionState.value = newState
  }

  override fun stop() {
    stopTalking()
    disconnect()
  }

  override fun send(event: Event) {
    logger.info { "Enqueuing: ${event.id} [relay=$url]" }
    send(listOf(ClientMessageType.EVENT.name, event))
  }

  override fun subscribe(filters: Set<Filter>, subscription: Subscription): Subscription = subscription.also {
    synchronized(heldSubscriptions) {
      subscriptions[it] = filters
      when (_authState.value) {
        AuthState.Authenticating, is AuthState.Failed -> heldSubscriptions[it] = filters
        else -> request(it, filters)
      }
    }
  }

  override fun unsubscribe(subscription: Subscription) {
    synchronized(heldSubscriptions) {
      subscriptions.remove(subscription)
      heldSubscriptions.remove(subscription)
    }
    send(listOf(ClientMessageType.CLOSE.name, subscription.id))
  }

  override val allEvents: Flow<Event> by lazy { relayMessages.filterIsInstance<EventMessage>().map { it.event } }

  private fun send(message: List<Any>) {
    queuedMessages.tryEmit(jsonListAdapter.toJson(message))
  }

  private fun upgrade(): Request = Request.Builder().url(url).apply(upgradeRequest).build()

  private fun request(subscription: Subscription, filters: Set<Filter>) =
    send(listOf<Any>(ClientMessageType.REQ.name, subscription.id).plus(filters.toList()))

  private fun followAuth(message: RelayMessage) {
    if (authenticator != null) when (message) {
      is AuthChallenge -> {
        challenge = message.challenge
        answer(authenticator, message.challenge)
      }
      is CommandResult -> if (message.eventId == authEventId) settle(message)
      is SubscriptionClosed -> if (message.prefix == MachinePrefix.AuthRequired) reauthenticate(authenticator, message)
      else -> {}
    }
  }

  private fun answer(authenticator: RelayAuthenticator, challenge: String) {
    synchronized(heldSubscriptions) { _authState.value = AuthState.Authenticating }
    val event = authenticator.respond(authRelayUrl, challenge)
    synchronized(heldSubscriptions) {
      authEventId = event?.id
      if (event == null) {
        _authState.value = AuthState.Unauthenticated
        releaseHeld()
      } else {
        logger.info { "Answering AUTH challenge: ${event.id} [relay=$url]" }
        queuedMessages.tryEmit(authResponseAdapter.toJson(AuthResponse(event)))
      }
    }
  }

  private fun settle(result: CommandResult) = synchronized(heldSubscriptions) {
    authEventId = null
    if (result.success) {
      _authState.value = AuthState.Authenticated
      releaseHeld()
    } else {
      logger.warn { "Relay refused AUTH: ${result.message} [relay=$url]" }
      _authState.value = AuthState.Failed(result.message)
    }
  }

  private fun reauthenticate(authenticator: RelayAuthenticator, closed: SubscriptionClosed) {
    val answerAgain = synchronized(heldSubscriptions) {
      val entry = subscriptions.entries.find { it.key.id == closed.subscriptionId }
      if (entry != null && reauthenticated.add(entry.key)) {
        heldSubscriptions[entry.key] = entry.value
        _authState.value != AuthState.Authenticating
      } else {
        false
      }
    }
    if (answerAgain) challenge?.let { answer(authenticator, it) }
  }

  private fun releaseHeld() {
    heldSubscriptions.forEach { (subscription, filters) -> request(subscription, filters) }
    heldSubscriptions.clear()
  }

  private suspend fun connect(after: Long = 0L) = coroutineScope {
    delay(after)
    logger.info { "Connecting to $url" }
    socket = client.newWebSocket(upgrade(), listener)
  }

  private suspend fun startTalking() = coroutineScope {
    messageSendingJob = CoroutineScope(Dispatchers.IO + CoroutineName(url)).launch {
      logger.info { "Starting send loop [relay=$url]" }
      queuedMessages.collect {
        logger.info { "Sending [relay=$url] $it" }
        if (socket?.send(it) != true) {
          logger.warn { "Failed to send on socket. Re-enqueueing & restarting. [relay=$url]" }
          queuedMessages.emit(it)
          restart()
        }
      }
    }
  }

  private fun restart() {
    stop()
    start()
    subscriptions.forEach { (sub, filters) ->
      subscribe(filters, sub)
    }
  }

  private fun stopTalking() {
    logger.info { "Stopping the send loop. [relay=$url]" }
    messageSendingJob?.cancel()
    messageSendingJob = null
  }

  private fun disconnect() {
    logger.info { "Disconnecting from $url" }
    if (socket?.close(1000, "Requested disconnection") == false) {
      logger.warn { "Unable to close socket cleanly. [relay=$url]" }
      socket?.cancel()
    }
  }

  companion object {
    val logger = KotlinLogging.logger {}
  }
}

enum class ConnectionState {
  Disconnected,
  Connecting,
  Connected,
  Failing,
  Disconnecting
}

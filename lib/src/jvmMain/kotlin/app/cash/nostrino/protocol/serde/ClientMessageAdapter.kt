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

package app.cash.nostrino.protocol.serde

import app.cash.nostrino.message.client.AuthResponse
import app.cash.nostrino.model.Event
import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.ToJson

class ClientMessageAdapter {

  @FromJson
  fun authResponseFromJson(
    reader: JsonReader,
    delegate: JsonAdapter<Event>
  ): AuthResponse {
    reader.beginArray()
    require(reader.nextString() == ClientMessageType.AUTH.name)
    val response = AuthResponse(delegate.fromJson(reader)!!)
    reader.endArray()
    return response
  }

  @ToJson
  fun authResponseToJson(response: AuthResponse) = listOf(ClientMessageType.AUTH.name, response.event)
}

/*
 * Copyright (c) 2025 Block, Inc.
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

import app.cash.nostrino.model.Filter
import app.cash.nostrino.model.Tag
import app.cash.nostrino.model.TextNote
import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson

private val tagKey = Regex("#[^ept]")

class ModelAdapter {

  @FromJson
  fun textNoteFromJson(text: String) = TextNote(text)

  @ToJson
  fun textNoteToJson(note: TextNote) = note.text

  @FromJson
  fun tagFromJson(strings: List<String>) = Tag.parseRaw(strings)

  @ToJson
  fun tagToJson(tag: Tag) = tag.toJsonList()

  @FromJson
  fun filterFromJson(reader: JsonReader, delegate: JsonAdapter<Filter>): Filter =
    (reader.readJsonValue() as Map<*, *>).entries
      .partition { (key, _) -> key is String && key.matches(tagKey) }
      .let { (tags, fields) ->
        delegate.fromJsonValue(fields.associate { it.toPair() })!!.copy(
          tags = tags.associate { (key, values) ->
            (key as String)[1] to (values as List<*>).map { it as String }.toSet()
          }
        )
      }

  @ToJson
  fun filterToJson(writer: JsonWriter, filter: Filter, delegate: JsonAdapter<Filter>) {
    writer.jsonValue(
      (delegate.toJsonValue(filter) as Map<*, *>) +
        filter.tags.entries.associate { (name, values) -> "#$name" to values.toList() }
    )
  }
}

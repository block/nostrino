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

package app.cash.nostrino.model

import app.cash.nostrino.crypto.PubKeyTest.Companion.arbPubKey
import app.cash.nostrino.model.ArbEventContent.arbFilter
import app.cash.nostrino.protocol.serde.NostrJson.moshi
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.pair
import io.kotest.property.arbitrary.set
import io.kotest.property.checkAll
import java.time.Instant

class FilterTest : StringSpec({

  "can add authors to existing filters" {
    val testData = Arb.pair(arbFilter, Arb.set(arbPubKey))
    checkAll(testData) { (filter, moreAuthors) ->
      val filterAuthorKeys = filter.plusAuthors(*moreAuthors.toTypedArray()).authors
      filterAuthorKeys shouldBe when (filter.authors) {
        null -> moreAuthors.map { it.key.hex() }
        else -> filter.authors?.plus(moreAuthors.map { it.key.hex() })
      }?.toSet()
    }
  }

  "can serde filters" {
    val adapter = moshi.adapter(Filter::class.java)
    checkAll(arbFilter) {
      adapter.fromJson(adapter.toJson(it)) shouldBe it
    }
  }

  "serialises tags as single-letter keys, keeping their case" {
    val filter = Filter(
      until = Instant.ofEpochSecond(1_700_000_000),
      tags = mapOf('h' to setOf("group"), 'P' to setOf("author"), 'd' to setOf("one", "two")),
    )
    val json = """{"until":1700000000,"#h":["group"],"#P":["author"],"#d":["one","two"]}"""
    val adapter = moshi.adapter(Filter::class.java)
    adapter.toJson(filter) shouldBe json
    adapter.fromJson(json) shouldBe filter
  }

  "keeps uppercase and lowercase tags of the same letter apart" {
    val filter = Filter(pTags = setOf("tagged"), tags = mapOf('P' to setOf("author")))
    val adapter = moshi.adapter(Filter::class.java)
    adapter.toJson(filter) shouldBe """{"#p":["tagged"],"#P":["author"]}"""
    adapter.fromJson(adapter.toJson(filter)) shouldBe filter
  }

  "rejects a tag that clashes with its named field" {
    shouldThrow<IllegalArgumentException> {
      Filter(eTags = setOf("event"), tags = mapOf('e' to setOf("other")))
    }
    shouldThrow<IllegalArgumentException> {
      Filter(pTags = setOf("tagged"), tags = mapOf('p' to setOf("other")))
    }
    shouldThrow<IllegalArgumentException> {
      Filter(tTags = setOf("topic"), tags = mapOf('t' to setOf("other")))
    }
  }

  "serialises a tag with an unset named field under the same key" {
    val adapter = moshi.adapter(Filter::class.java)
    adapter.toJson(Filter(tags = mapOf('e' to setOf("event")))) shouldBe """{"#e":["event"]}"""
  }

})

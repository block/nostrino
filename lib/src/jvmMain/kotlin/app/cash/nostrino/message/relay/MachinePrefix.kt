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

package app.cash.nostrino.message.relay

/** The machine-readable prefix a relay puts before the reason in OK and CLOSED messages, as in `"duplicate: ..."`. */
enum class MachinePrefix(val code: String) {
  AuthRequired("auth-required"),
  Restricted("restricted"),
  RateLimited("rate-limited"),
  Duplicate("duplicate"),
  Blocked("blocked"),
  Invalid("invalid"),
  Pow("pow"),
  Mute("mute"),
  Error("error");

  companion object {
    fun of(message: String?): MachinePrefix? =
      message?.substringBefore(':', missingDelimiterValue = "")?.let { code -> values().find { it.code == code } }
  }
}

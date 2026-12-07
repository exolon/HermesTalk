package org.hermestalk.aac.data.model

import kotlinx.serialization.json.Json

object ObfJson {
    val codec: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
        prettyPrint = true
    }
}

package io.github.shivytyahoo.glidetube.innertube.models.body

import io.github.shivytyahoo.glidetube.innertube.models.Context
import kotlinx.serialization.Serializable

/** POST /youtubei/v1/visitor_id: mints a fresh visitorData for this device. */
@Serializable
data class VisitorIdBody(
    val context: Context,
)

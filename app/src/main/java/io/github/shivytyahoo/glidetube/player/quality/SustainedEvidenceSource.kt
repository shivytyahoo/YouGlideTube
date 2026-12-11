package io.github.shivytyahoo.glidetube.player.quality

/**
 * What a bandwidth meter can say about sustained throughput: how many completed transfers
 * the median rests on, and the median itself. The TV climb gate reads this instead of the
 * burst-prone live estimate, so a 4K climb needs demonstrated throughput, not one fast chunk.
 * Implemented by [io.github.shivytyahoo.glidetube.player.factory.CappedBandwidthMeter]; a
 * meter that cannot answer reports zero samples and a null median, which never climbs.
 */
internal interface SustainedEvidenceSource {
    val sustainedSampleCount: Int
    val sustainedBps: Long?
}

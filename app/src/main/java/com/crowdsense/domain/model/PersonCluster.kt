package com.crowdsense.domain.model

data class ClusterAttachment(
    val trackId: String,
    val deviceClass: DeviceClass,
    val affinity: Double,
    val isAmbiguous: Boolean,
    val secondBestAffinity: Double? = null
)

data class PersonCluster(
    val id: String,
    val anchorTrackId: String,
    val anchorClass: DeviceClass,
    val memberTrackIds: List<String>,
    val attachments: List<ClusterAttachment>,
    val existenceProbability: Double,
    val hasAmbiguousAttachment: Boolean,
    val groupId: String? = null,
    val mergedHotspotTrackIds: List<String> = emptyList(),
    val isHotspotOnlyCandidate: Boolean = false
)

data class DetectedGroup(
    val id: String,
    val clusterIds: List<String>,
    val size: Int,
    val averagePairwiseCorrelation: Double
)

data class ClusterOutput(
    val clusters: List<PersonCluster>,
    val groups: List<DetectedGroup>
)

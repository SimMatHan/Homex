package dk.simon.plexhome.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

/** GET {server}/identity – see fixtures/pms_identity.json. */
@Serializable
data class IdentityResponse(
    @SerialName("MediaContainer") val mediaContainer: IdentityContainer,
)

@Serializable
data class IdentityContainer(
    val machineIdentifier: String,
    val version: String? = null,
    val claimed: Boolean? = null,
)

/** GET {server}/ – see fixtures/pms_root.json. Only the fields we use are modelled. */
@Serializable
data class ServerRootResponse(
    @SerialName("MediaContainer") val mediaContainer: ServerRootContainer,
)

@Serializable
data class ServerRootContainer(
    val friendlyName: String,
    val machineIdentifier: String,
    val version: String? = null,
    val platform: String? = null,
)

/**
 * The generic `{"MediaContainer": {...}}` envelope used by library, hub and metadata endpoints.
 * See fixtures/pms_library_*.json, pms_hubs_*.json, pms_metadata_*.json, pms_section_*.json.
 */
@Serializable
data class MediaContainerResponse(
    @SerialName("MediaContainer") val mediaContainer: MediaContainerDto,
)

@Serializable
data class MediaContainerDto(
    val size: Int = 0,
    val totalSize: Int? = null,
    val offset: Int? = null,
    @SerialName("Metadata") val metadata: List<MetadataDto> = emptyList(),
    @SerialName("Directory") val directories: List<DirectoryDto> = emptyList(),
    @SerialName("Hub") val hubs: List<HubDto> = emptyList(),
)

/** A library section from /library/sections (also "All episodes" entries in children lists). */
@Serializable
data class DirectoryDto(
    @Serializable(with = LenientStringSerializer::class) val key: String,
    val type: String? = null,
    val title: String = "",
    val hidden: Int? = null,
)

@Serializable
data class HubDto(
    val hubIdentifier: String? = null,
    val title: String = "",
    val type: String? = null,
    val size: Int = 0,
    @SerialName("Metadata") val metadata: List<MetadataDto> = emptyList(),
)

@Serializable
data class MetadataDto(
    @Serializable(with = LenientStringSerializer::class) val ratingKey: String,
    val key: String? = null,
    val type: String = "",
    val title: String = "",
    val titleSort: String? = null,
    val originalTitle: String? = null,
    val summary: String? = null,
    val tagline: String? = null,
    val year: Int? = null,
    val originallyAvailableAt: String? = null,
    val contentRating: String? = null,
    val studio: String? = null,
    val audienceRating: Double? = null,
    /** Source of [audienceRating], e.g. `imdb://image.rating` or `themoviedb://image.rating`. */
    val audienceRatingImage: String? = null,
    /** All ratings (IMDb, Rotten Tomatoes, TMDB). Only on full metadata and related hubs. */
    @SerialName("Rating") val ratings: List<RatingDto> = emptyList(),
    val thumb: String? = null,
    val art: String? = null,
    val duration: Long? = null,
    val viewOffset: Long? = null,
    val viewCount: Int? = null,
    val lastViewedAt: Long? = null,
    val addedAt: Long? = null,
    val index: Int? = null,
    val parentIndex: Int? = null,
    @Serializable(with = LenientStringSerializer::class) val parentRatingKey: String? = null,
    val parentTitle: String? = null,
    val parentThumb: String? = null,
    @Serializable(with = LenientStringSerializer::class) val grandparentRatingKey: String? = null,
    val grandparentTitle: String? = null,
    val grandparentThumb: String? = null,
    val grandparentArt: String? = null,
    val leafCount: Int? = null,
    val viewedLeafCount: Int? = null,
    val childCount: Int? = null,
    val librarySectionID: Int? = null,
    val librarySectionTitle: String? = null,
    @SerialName("Genre") val genres: List<TagDto> = emptyList(),
    @SerialName("Director") val directors: List<TagDto> = emptyList(),
    @SerialName("Role") val roles: List<TagDto> = emptyList(),
    @SerialName("Guid") val guids: List<GuidDto> = emptyList(),
    @SerialName("Media") val media: List<MediaDto> = emptyList(),
    @SerialName("OnDeck") val onDeck: OnDeckDto? = null,
    /** Artwork by type: coverPoster, background, clearLogo (transparent title logo), snapshot, … */
    @SerialName("Image") val images: List<ImageDto> = emptyList(),
    /** Only with includeMarkers=1: intro and credits ranges. */
    @SerialName("Marker") val markers: List<MarkerDto> = emptyList(),
)

@Serializable
data class ImageDto(val type: String? = null, val url: String? = null)

@Serializable
data class MarkerDto(
    val type: String,
    val startTimeOffset: Long,
    val endTimeOffset: Long,
    val final: Boolean? = null,
)

@Serializable
data class TagDto(val tag: String)

@Serializable
data class GuidDto(val id: String)

@Serializable
data class OnDeckDto(
    @SerialName("Metadata") val metadata: MetadataDto? = null,
)

@Serializable
data class MediaDto(
    val id: Long? = null,
    val duration: Long? = null,
    val videoResolution: String? = null,
    val container: String? = null,
    @SerialName("Part") val parts: List<PartDto> = emptyList(),
)

@Serializable
data class PartDto(
    val id: Long? = null,
    val key: String? = null,
    val duration: Long? = null,
    val container: String? = null,
    /** Only in single-item metadata. */
    @SerialName("Stream") val streams: List<StreamDto> = emptyList(),
)

/** streamType: 1 = video, 2 = audio, 3 = subtitle. Sidecar subtitles have a `key`. */
@Serializable
data class StreamDto(
    val id: Long,
    val streamType: Int,
    val codec: String? = null,
    val languageCode: String? = null,
    val languageTag: String? = null,
    val displayTitle: String? = null,
    val extendedDisplayTitle: String? = null,
    val title: String? = null,
    val selected: Boolean? = null,
    val default: Boolean? = null,
    val forced: Boolean? = null,
    val key: String? = null,
)

/** Plex sometimes sends ids as numbers and sometimes as strings (e.g. grandparentRatingKey). */
object LenientStringSerializer : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("LenientString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String =
        if (decoder is JsonDecoder) decoder.decodeJsonElement().jsonPrimitive.content else decoder.decodeString()

    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
}

/** One entry of Plex's `Rating` list: `{"image": "imdb://image.rating", "value": 8.9, "type": "audience"}`. */
@Serializable
data class RatingDto(val image: String = "", val value: Double? = null, val type: String? = null)

package edu.kit.ifv.application.config.locations

import edu.kit.ifv.application.config.locations.GeometryFile.Companion.GEO_JSON
import edu.kit.ifv.application.config.locations.GeometryFile.Companion.GEO_PACKAGE
import kotlin.io.path.extension

/**
 * All errors of the config, each starting with the config path it refers to (e.g. `WORK:` or `global.landUse:`);
 * empty if valid. The config classes do not check themselves, so all errors are reported at once.
 */
fun LocationGenerationConfig.collectConfigErrors(): List<String> = sourceFileErrors() +
    global.globalErrors() +
    homePurposeErrors() +
    sameAsErrors() +
    purposes.flatMap { (purpose, config) -> global.dispatchPurposeConfigValidation(purpose, config) }

/**
 * The home purpose must not be an opportunity: home locations are generated per household, and the opportunity
 * would replace the home location settings.
 */
private fun LocationGenerationConfig.homePurposeErrors(): List<String> {
    val home = homeLocations?.purpose ?: return emptyList()
    return if (home in opportunities) {
        listOf("$home: opportunities must not use the home purpose $home (homeLocations.purpose)")
    } else {
        emptyList()
    }
}

/** Problems of the file formats of all zone, land-use and building sources. */
private fun LocationGenerationConfig.sourceFileErrors(): List<String> {
    val globalSources = listOfNotNull(
        global.zones.takeUnless { it.isVisumNet }?.let { "global.zones" to GeometryFile(it) },
        global.landUse?.let { "global.landUse" to GeometryFile(it) },
        global.buildings?.let { "global.buildings" to GeometryFile(it) },
    )

    val purposeSources = purposes.flatMap { (purpose, config) ->
        listOfNotNull(
            config.landUse?.let { "$purpose.landUse" to GeometryFile(it) },
        ) + specificSourcesOf(purpose, config)
    }
    return (globalSources + purposeSources).mapNotNull { (name, source) ->
        source.fileSpecificError()?.let { "$name: $it" }
    }
}

private fun specificSourcesOf(purpose: String, config: PurposeLocationConfig): List<Pair<String, GeometryFile>> =
    when (val location = config.location) {
        is BuildingAlgorithm -> listOfNotNull(
            location.buildings?.let { buildings -> "$purpose.buildings" to GeometryFile(buildings) },
        )

        else -> emptyList()
    }

internal fun GeometryFile.fileSpecificError(): String? = when {
    !isVisumNet && file.extension.lowercase() !in GEO_JSON + GEO_PACKAGE ->
        "unsupported file $file, use GeoJSON, GeoPackage or a Visum net file"

    layer != null && !isGeoPackage && !isVisumNet ->
        "layer $layer is specified, but given file is neither GeoPackage nor Visum net file: $file"

    property.isEmpty() -> "the property holding the zone id or type is required for $file"

    else -> null
}

private fun GlobalLocationConfig.globalErrors(): List<String> =
    landUseWeights.errors("global.landUseWeights") + network?.roadAccess.errors("global.network.roadAccess")

private fun RoadMatching?.errors(name: String): List<String> =
    if (this is NearestLinkInZone && linkSelection == LinkSelection.MIN_LENGTH_IN_ZONE && minLengthInZone == null) {
        listOf("$name: linkSelection MIN_LENGTH_IN_ZONE requires minLengthInZone")
    } else {
        emptyList()
    }

internal fun LandUseWeightsConfig?.errors(name: String): List<String> = if (this == null) {
    emptyList()
} else {
    listOfNotNull(
        "$name: needs either a file or weights".takeIf { (weights == null) == (file == null) },
        "$name: purposeColumn is only used with a file".takeIf { purposeColumn != null && file == null },
        "$name: label selects rows of the purposeColumn, set it too".takeIf { label != null && purposeColumn == null },
    )
}

internal fun RoadAccessConfig.errors(purpose: String): List<String> = if (addLateralDistance && !snapToRoad) {
    listOf("$purpose.nearestRoadAccess: addLateralDistance requires snapToRoad")
} else {
    emptyList()
}

/** `sameAs` must name a purpose defined before (home first, then the opportunities in file order). */
private fun LocationGenerationConfig.sameAsErrors(): List<String> {
    val names = purposes.keys.toList()
    return opportunities.mapNotNull { (purpose, config) ->
        val reference = config.sameAs ?: return@mapNotNull null
        when {
            reference !in names -> "$purpose: sameAs references the undefined purpose $reference"

            names.indexOf(reference) >= names.indexOf(purpose) ->
                "$purpose: sameAs references $reference, which is not defined before $purpose;" +
                    " sameAs may only reference previously defined purposes"

            else -> null
        }
    }
}

package edu.kit.ifv.application.config.locations

/** Errors of the settings of one purpose: road access, land-use weights, placement and number of locations. */
internal fun GlobalLocationConfig.dispatchPurposeConfigValidation(purpose: String, config: PurposeLocationConfig) =
    config.nearestRoadAccess.errors(purpose) +
        config.landUseWeights.errors("$purpose.landUseWeights") +
        when (config) {
            is HomeLocationConfig -> validateHomeLocation(purpose, config)
            is OpportunityConfig -> validateOpportunityPurpose(purpose, config)
        }

private fun GlobalLocationConfig.validateHomeLocation(purpose: String, config: HomeLocationConfig) =
    validateLocationAlgorithm(purpose, config) // add home location specific config validation here if needed

private fun GlobalLocationConfig.validateOpportunityPurpose(purpose: String, config: OpportunityConfig) =
    validateSameAs(purpose, config) +
        validateNumberOfLocations(purpose, config) +
        validateLocationAlgorithm(purpose, config)

private fun GlobalLocationConfig.validateNumberOfLocations(purpose: String, config: OpportunityConfig): List<String> {
    val model = config.numberOfLocations as? FromAttractivity ?: return emptyList()
    return listOfNotNull(
        "$purpose: numberOfLocations by ATTRACTIVITY_* requires global.attractivity".takeIf { attractivity == null },
        "$purpose: numberOfLocations.averageSize must be positive".takeIf { model.averageSize <= 0.0 },
        "$purpose: numberOfLocations.stdDeviation must not be negative".takeIf {
            model is FromScaledLogNormalAttractivity && model.stdDeviation < 0.0
        },
    )
}

/** An opportunity has either its own location settings or takes all of them from the `sameAs` purpose. */
private fun validateSameAs(purpose: String, config: OpportunityConfig): List<String> {
    val ownSettings = config.nearestRoadAccess != RoadAccessConfig.DISABLED ||
        config.landUse != null ||
        config.landUseWeights != null
    return when {
        (config.location == null) == (config.sameAs == null) -> listOf("$purpose: needs either location or sameAs")

        config.sameAs != null && ownSettings -> listOf(
            "$purpose: sameAs takes nearestRoadAccess, landUse and landUseWeights from the referenced purpose," +
                " do not set them",
        )

        else -> emptyList()
    }
}

private fun GlobalLocationConfig.validateLocationAlgorithm(purpose: String, config: PurposeLocationConfig) =
    config.location?.let { validateAlgorithm(purpose, config, it) } ?: emptyList()

private fun GlobalLocationConfig.validateAlgorithm(
    purpose: String,
    config: PurposeLocationConfig,
    location: LocationAlgorithm,
): List<String> = when (location) {
    is AroundCentroid -> emptyList()
    is Buildings -> validateHasLandUse(purpose, config, location) + validateBuildings(purpose, location)
    is BuildingsByType -> validateHasLandUse(purpose, config, location) + validateBuildings(purpose, location)
    is RandomInLandUse -> validateHasLandUse(purpose, config, location)
} + validateNetwork(purpose, config)

private fun GlobalLocationConfig.validateNetwork(purpose: String, config: PurposeLocationConfig) =
    if (config.nearestRoadAccess.enabled && networkFile == null) {
        listOf("$purpose: nearestRoadAccess requires global.network (file, or zones from a Visum net file)")
    } else {
        emptyList()
    }

private fun GlobalLocationConfig.validateHasLandUse(
    purpose: String,
    config: PurposeLocationConfig,
    location: LocationAlgorithm,
) = buildList {
    val algorithm = location::class.simpleName
    if (config.landUse == null && landUse == null) {
        add("$purpose: $algorithm requires landUse, but none is specified; define it globally or for the purpose")
    }
    if (config.landUseWeights == null && landUseWeights == null) {
        add(
            "$purpose: $algorithm requires landUseWeights, but none are specified;" +
                " define them globally or for the purpose",
        )
    }
}

private fun GlobalLocationConfig.validateBuildings(purpose: String, location: BuildingAlgorithm) =
    if (location.buildings == null && buildings == null) {
        listOf(
            "$purpose: requires buildings, but none are specified; define them globally or for the location algorithm",
        )
    } else {
        emptyList()
    }

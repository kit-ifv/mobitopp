package edu.kit.ifv.application.steps.parser
import edu.kit.ifv.NetfileParser
import edu.kit.ifv.Srid
import edu.kit.ifv.UtmZone
import edu.kit.ifv.VisumLocale
import edu.kit.ifv.application.steps.HasMutableRoadNetwork
import edu.kit.ifv.core.modelsteps.Context
import edu.kit.ifv.core.modelsteps.steps.modelStep
import edu.kit.ifv.core.modelsteps.validation.validateFileReadAccess
import edu.kit.ifv.domain.shared.location.road.MidpointLocatableGraph
import java.nio.file.Path
import kotlin.io.path.name

/**
 * Loads a road network from a Visum .net file.
 *
 * This step parses the specified Visum file and initializes the [roadNetwork] of the context.
 *
 * @receiver The simulation context which can store a road network.
 * @param file The path to the Visum .net file.
 * @param localeLambda A lambda to configure the [VisumLocale] used during parsing.
 * @param srid metric CRS (EPSG code) of the road network's spatial queries, e.g. ETRS89 / UTM 32N.
 */
fun HasMutableRoadNetwork.loadVisumNetwork(
    file: Path,
    localeLambda: VisumLocale.() -> Unit = {},
    srid: Int = Srid.ETRS89_UTM32N.code,
) = modelStep(
    "Load visum road network from ${file.name}",
    listOf({ validateLoadVisumNetwork(file) }),
) {
    val locale = VisumLocale()
    locale.localeLambda()

    roadNetwork = MidpointLocatableGraph(
        NetfileParser(
            file = file,
            locale = locale,
            utmZone = UtmZone.ofOrDefault(srid),
        ).parseNetwork {},
        srid,
    )
}

private fun Context.validateLoadVisumNetwork(file: Path): Boolean = validateFileReadAccess(
    file,
    fileDescription = "Visum Net File containing road network data",
)

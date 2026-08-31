package edu.kit.ifv.domain.simulation.parser
import edu.kit.ifv.core.modelsteps.resources.Repository
import edu.kit.ifv.domain.shared.enums.Mode
import edu.kit.ifv.domain.shared.location.Impedance
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.simulation.data.sharing.MutableSharingProvider
import edu.kit.ifv.domain.simulation.data.sharing.MutableSharingStation
import edu.kit.ifv.domain.simulation.data.sharing.SharingProviderId
import edu.kit.ifv.domain.simulation.data.sharing.SharingStationId
import edu.kit.ifv.units.Distance
import edu.kit.ifv.utils.ErrorHandling
import edu.kit.ifv.utils.csv.CsvParser
import edu.kit.ifv.utils.csv.Row
import edu.kit.ifv.utils.csv.int
import edu.kit.ifv.utils.csv.long

// operating hours
@Suppress("MagicNumber")
val allDay = 0..24

// id providers
object GlobalSharingProviderIdCounter : (Row) -> SharingProviderId {
    private var counter = 0L
    override operator fun invoke(row: Row) = SharingProviderId(counter++)
}

object GlobalSharingStationIdCounter : (Row) -> SharingStationId {
    private var counter = 0L
    override operator fun invoke(row: Row) = SharingStationId(counter++)
}

// parsers for zones by foot
fun onlySameZoneByFoot(): (Row, Mode, LocationId, GetZone) -> List<Zone<HasRegionType>> = {
        _,
        _,
        stationLocation,
        getZone,
    ->
    listOf(getZone(stationLocation.zoneId))
}

fun parseCommaSeparatedZones(column: String): (Row, Mode, LocationId, GetZone) -> List<Zone<HasRegionType>> = {
        row,
        _,
        _,
        getZone,
    ->
    row(column).split(',').map { getZone(ZoneId(it.toLong())) }
}

fun filterZonesByFootInRadius(
    threshold: Distance,
    zoneRepository: Repository<Zone<*>, LocationId>,
    impedance: Impedance,
): (
    Row,
    Mode,
    StandardLocation,
    GetZone,
) -> List<Zone<*>> = { _, mode, stationLocation, getZone ->
    val zone = getZone(stationLocation.zoneId)
    zoneRepository.elements.filter {
        impedance.distance(zone.id, it.id, mode) <= threshold
    }.toList()
}

typealias GetZone = (ZoneId) -> Zone<HasRegionType>

data class SharingProviderByStationCsvConfig(
    var columns: SharingProviderByStationCsvColumns = SharingProviderByStationCsvColumns(),
    var sharingMode: Mode,
    var getZone: GetZone,
    var zonesByFoot: (Row, Mode, LocationId, GetZone) -> List<Zone<HasRegionType>>,
    var locationParser: (Row, Zone<HasRegionType>) -> LocationId,
    var providerIdSource: (Row) -> SharingProviderId,
    var stationIdSource: (Row) -> SharingStationId,
    var operatingHours: IntRange,
    var errorHandling: ErrorHandling,
    val seed: Long,
)

data class SharingProviderByStationCsvColumns(
    val provider: String = "owner",
    val numVehicles: String = "numVehicles",
    val uid: String = "uid",
    val name: String = "name",
    val zone: String = "zone",
)

fun sharingProviderStationParser(csvConfig: SharingProviderByStationCsvConfig): CsvParser<MutableSharingProvider> =
    csvConfig.run {
        val providers = mutableMapOf<String, MutableSharingProvider>()

        CsvParser.Companion { row ->

            val providerName = row(columns.provider)
            var newProvider = false
            val provider = providers.computeIfAbsent(providerName) { n ->
                newProvider = true
                MutableSharingProvider(providerIdSource(row)) {
                    this.name = n
                    this.mode = sharingMode
                    this.operatingHours = csvConfig.operatingHours
                }
            }

            val uid = row(columns.uid)
            val name = row(columns.name)
            val initVehicles = row.int(columns.numVehicles)
            val zone = getZone(ZoneId(row.long(columns.zone)))
            val location = locationParser(row, zone)
            val zonesByFoot = zonesByFoot(row, sharingMode, location, getZone)

            MutableSharingStation(stationIdSource(row), owner = provider) {
                this.uid = uid
                this.name = name
                this.location = location
                this.initialVehicleCount = initVehicles
                this.zonesByFoot.addAll(zonesByFoot)
            }

            provider.takeIf { newProvider }
        }
    }

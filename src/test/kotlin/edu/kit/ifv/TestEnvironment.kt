package edu.kit.ifv

import edu.kit.ifv.domain.shared.car.CarId
import edu.kit.ifv.domain.shared.car.CarSegment
import edu.kit.ifv.domain.shared.car.engine.CarEngineStatistics
import edu.kit.ifv.domain.shared.car.engine.EngineType
import edu.kit.ifv.domain.shared.car.engine.buildEngine
import edu.kit.ifv.domain.shared.data.activity.ActivityId
import edu.kit.ifv.domain.shared.data.household.HouseholdId
import edu.kit.ifv.domain.shared.data.person.PersonId
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.enums.LegacyActivityType
import edu.kit.ifv.domain.shared.enums.ZoneClassification
import edu.kit.ifv.domain.shared.enums.areatype.RegioStaR17
import edu.kit.ifv.domain.shared.enums.areatype.RegionType
import edu.kit.ifv.domain.shared.enums.household.EconomicStatus
import edu.kit.ifv.domain.shared.enums.person.ChargingInfluence
import edu.kit.ifv.domain.shared.enums.person.Employment
import edu.kit.ifv.domain.shared.enums.person.Graduation
import edu.kit.ifv.domain.shared.enums.person.Sex
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.StandardLocationImpl
import edu.kit.ifv.domain.shared.location.jts.PointCreator
import edu.kit.ifv.domain.shared.location.road.RoadAccess
import edu.kit.ifv.domain.shared.location.zone.MaximalZone
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasRegionType
import edu.kit.ifv.domain.shared.location.zone.attributes.MaximumZoneAttributes
import edu.kit.ifv.domain.shared.location.zone.toZoneId
import edu.kit.ifv.domain.simulation.data.MutablePlannedActivity
import edu.kit.ifv.domain.simulation.data.car.MutablePrivateCar
import edu.kit.ifv.domain.simulation.data.car.PrivateCar
import edu.kit.ifv.domain.simulation.data.drt.DrtProvider
import edu.kit.ifv.domain.simulation.data.household.Household
import edu.kit.ifv.domain.simulation.data.household.MutableHousehold
import edu.kit.ifv.domain.simulation.data.person.MutablePerson
import edu.kit.ifv.domain.simulation.data.sharing.MutableSharingProvider
import edu.kit.ifv.domain.simulation.data.sharing.MutableSharingStation
import edu.kit.ifv.domain.simulation.data.sharing.SharingProvider
import edu.kit.ifv.domain.simulation.data.sharing.SharingStation
import edu.kit.ifv.domain.simulation.data.sharing.SharingStationId
import edu.kit.ifv.units.Distance
import edu.kit.ifv.units.euros
import edu.kit.ifv.units.meters
import edu.kit.ifv.units.share
import edu.kit.ifv.utils.units.AbsoluteTime
import edu.kit.ifv.utils.units.sinceStart
import org.locationtech.jts.geom.Point
import kotlin.random.Random
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.toDuration

val BIELEFELD = PointCreator.createWGS(8.531007, 52.019101)

fun main() {
    val b = BIELEFELD
    println(b)
}
val TEST_ZONE =
    MaximalZone(LocationId.create(42.toZoneId()), ZoneTestAttributesFake())

class TestZone(override val id: LocationId, override val attributes: HasRegionType) : Zone<HasRegionType> {
    override val zoneId: ZoneId = id.zoneId
    private class AttributeImpl(override val regionType: RegionType) : HasRegionType

    constructor(zoneId: Number, regionType: RegionType = RegioStaR17.URBAN_AREA_METRO) : this(
        LocationId.create(zoneId.toZoneId()),
        AttributeImpl(regionType),
    )

    override val centroidLocation: Point = BIELEFELD
}

fun generateZones(numElements: Int): List<MaximalZone> = (0..<numElements).map {
    MaximalZone(it.toZoneId().toLocationId(), attributes = ZoneTestAttributesFake())
}

class ZoneTestAttributesFake(
    override val visumId: Long = 1,
    override val name: String = "Noname",
    override val classification: ZoneClassification = ZoneClassification.STUDY_AREA,
    override val isDestination: Boolean = true,
    override val relief: Distance = 0.meters,
    override val regionType: RegionType = RegioStaR17.URBAN_AREA_METRO,
    override val parkingPlaces: Int = 42,
    override val centroid: Point = BIELEFELD,
) : MaximumZoneAttributes

fun Zone<HasRegionType>.generateSharingStation(
    sharingProvider: MutableSharingProvider,
    vehicles: Int,
): SharingStation = MutableSharingStation(
    SharingStationId(sharingProvider.numberOfVehicles.toLong()),
    sharingProvider,
) {
    this.uid = "${this.id} Station"
    this.name = "noName"
    this.location = LocationId.withNewLocations {
        StandardLocationImpl(LocationId.next(zoneId), BIELEFELD, this@generateSharingStation).id
    }
    this.zonesByFoot.add(this@generateSharingStation)
    this.initialVehicleCount = vehicles
}

// fun generateZoneLocations(numElements: Int): List<StandardLocation> {
//    return (0..<numElements).map {
//        val testZone = TestZone(it.toLong())
//        StandardLocation(testZone.centroid.position, zone = testZone, roadAccess = RoadAccess.INVALID)
//    }
// }

// test fixtures create their locations with new ids, see LocationId.withNewLocations
fun Zone<HasRegionType>.point(point: Point): StandardLocation = LocationId.withNewLocations {
    StandardLocation(LocationId.next(this.zoneId), point, zone = this, roadAccess = RoadAccess.INVALID)
}

fun Long.toRoadPositionInZone(zone: Zone<HasRegionType>): StandardLocation = LocationId.withNewLocations {
    StandardLocation(LocationId.next(zone.zoneId), BIELEFELD, zone, RoadAccess(this, 0.5.share()))
}

val testHousehold = TEST_ZONE.generateHousehold(1) {
    householdNumber = 1
}

data class PersonSpawnLimits(
    val age: IntRange = 0..100,
    val employment: Collection<Employment> = Employment.entries,
    val sex: Collection<Sex> = Sex.entries,
    val graduation: Collection<Graduation> = Graduation.entries,
    val income: IntRange = 0..10000,
    val hasBike: List<Boolean> = listOf(true, false),
    val hasCommuterTicket: List<Boolean> = listOf(true, false),
    val hasLicense: List<Boolean> = listOf(true, false),
)

val spawnDrivers = PersonSpawnLimits(
    hasLicense = listOf(true),
    age = 18..100,
)

class HouseholdSpawnLimits(
    val numCars: IntRange = 0..5,
    val numPersons: IntRange = 0..5,
    val economicStatus: Collection<EconomicStatus> = EconomicStatus.entries,

)

@Suppress("LongParameterList")
fun Zone<HasRegionType>.generateHouseholds(
    num: Int,
    random: Random = Random(1),
    spawnLimits: HouseholdSpawnLimits = HouseholdSpawnLimits(),
    personLimits: PersonSpawnLimits = PersonSpawnLimits(),
    memberships: MutableList<SharingProvider> = mutableListOf(),
    drtMemberships: MutableList<DrtProvider>,
    personScope: (MutablePerson) -> Unit = {},
): List<Household> = (0..<num).map {
    val h = generateHousehold(it + this@generateHouseholds.id.value * 100) {
        incomePerMonth = 0.euros
        economicStatus = spawnLimits.economicStatus.random(random)
        // TODO we could use this.random, since household is a stochastic actor
        householdNumber = -1
    }
    repeat(spawnLimits.numCars.random(random)) {
        h.spawnCar()
    }

    h.generatePersons(
        spawnLimits.numPersons.random(random),
        random,
        personLimits,
        memberships,
        drtMemberships,
        personScope,
    )
    h
}

@Suppress("LongParameterList")
fun Collection<Zone<HasRegionType>>.generateHouseholds(
    num: Int,
    random: Random = Random(1),
    spawnLimits: HouseholdSpawnLimits = HouseholdSpawnLimits(),
    personLimits: PersonSpawnLimits = PersonSpawnLimits(),
    memberships: MutableList<SharingProvider> = mutableListOf(),
    drtMemberships: MutableList<DrtProvider> = mutableListOf(),
    personScope: (MutablePerson) -> Unit = {},
): List<Household> = flatMap {
    it.generateHouseholds(
        num,
        random,
        spawnLimits,
        personLimits,
        memberships,
        drtMemberships,
        personScope,
    )
}

@Suppress("LongParameterList")
fun MutableHousehold.generatePersons(
    num: Int,
    random: Random = Random(1),
    spawnLimits: PersonSpawnLimits = PersonSpawnLimits(),
    memberships: List<SharingProvider>,
    drtMemberships: MutableList<DrtProvider>,
    personScope: (MutablePerson) -> Unit = {},
): List<MutablePerson> = (0..<num).map {
    generateAndAddPerson(it.toLong() + this@generatePersons.id.value * 100) {
        age = spawnLimits.age.random(random)
        employment = spawnLimits.employment.random(random)
        sex = spawnLimits.sex.random(random)
        graduation = spawnLimits.graduation.random(random)
        income = spawnLimits.income.random(random).euros
        hasBike = spawnLimits.hasBike.random(random)
        hasCommuterTicket = spawnLimits.hasCommuterTicket.random(random)
        hasLicense = spawnLimits.hasLicense.random(random)
        sharingMemberships.addAll(memberships)
        this.drtMemberships.addAll(drtMemberships)

        personScope(this)
    }
}

fun MutablePerson.generateActivitySchedule(num: Int, random: Random) {
    val range = 0.days.sinceStart..1.days.sinceStart
    val targets = List(num) { range.random(random) }.sorted().distinct()

    targets.zipWithNext { a, b ->

        val act = MutablePlannedActivity(
            id = ActivityId(-1L),
            this.id,
            seed = 42L,
        ) {
            activityType = LegacyActivityType.entries.random(random)
            observedTripDuration = 0.minutes
            startTime = a
            duration = (b - a) / 2
        }

        this.plannedActivities.add(act)
    }
}

fun ClosedRange<AbsoluteTime>.random(random: Random = Random(1)): AbsoluteTime {
    val rangeInSeconds = (start.secondsSinceStart..endInclusive.secondsSinceStart)
    val randomSeconds = random.nextLong(rangeInSeconds.first, rangeInSeconds.last)
    return randomSeconds.seconds.sinceStart
}

class ActivitySpawnLimits(
    val startTime: IntRange = 0..20,
    val endTime: IntRange = 0..20,
    val types: Collection<ActivityType> = LegacyActivityType.entries,
)

// fun Collection<Zone<HasRegionType>>.generateActivities(
//    num: Int,
//    random: Random = Random(1),
//    spawnLimits: ActivitySpawnLimits = ActivitySpawnLimits(),
// ): List<Activity> = (0..<num).map {
//    RawActivity(
//        this.random(random).point(BIELEFELD),
//        spawnLimits.startTime.random(random).toAbsoluteTime(),
//        spawnLimits.endTime.random(random).toAbsoluteTime(),
//        type = spawnLimits.types.random(random),
//
//    )
// }

fun Int.toAbsoluteTime(): AbsoluteTime = AbsoluteTime(toDuration(DurationUnit.HOURS))

fun MutableHousehold.spawnCar(lambda: MutablePrivateCar.() -> Unit = {}): PrivateCar = MutablePrivateCar(
    id = CarId(cars.size + 1L),
    owner = this,
) {
    segment = CarSegment.MIDSIZE
    seats = 4
    val engineType = EngineType.COMBUSTION
    engine = CarEngineStatistics().buildEngine(segment, engineType)
    location = owner.location
}.apply(lambda)

fun MutableHousehold.generateAndAddPerson(builder: (Long, MutableHousehold) -> MutablePerson): MutablePerson {
    val person = builder(members.size + 1L, this)
    return person
}

fun MutableHousehold.generatePerson(id: Long, lambda: MutablePerson.() -> Unit = {}): MutablePerson {
    val builder = MutablePerson(
        id = PersonId(id),
        household = this,
        seed = 42L,
    ) {
        eMobilityAcceptance = 0.share()
        chargingInfluence = ChargingInfluence.NEVER
        age = 20
        employment = Employment.NONE
        sex = Sex.MALE
        graduation = Graduation.UNDEFINED
        income = 0.euros
        hasBike = false
        hasCommuterTicket = false
        hasLicense = false

        lambda()
    }
    return builder
}

fun MutablePerson.generatePlannedActivity(
    id: Long,
    seed: Long = 1L,
    lambda: MutablePlannedActivity.() -> Unit,
): MutablePlannedActivity {
    val mutable = MutablePlannedActivity(ActivityId(id), this.id, seed)
    mutable.apply(lambda)
    return mutable
}

fun MutableHousehold.generateAndAddPerson(id: Long, lambda: MutablePerson.() -> Unit): MutablePerson {
    val person = generatePerson(id, lambda)

    members.add(person) // TODO should now be handled in MutablePerson init
    return person
}

fun Zone<HasRegionType>.build(builder: () -> MutableHousehold, roadIndex: Long = -1L): MutableHousehold {
    val household = builder().apply { location = roadIndex.toRoadPositionInZone(this@build).id }
    return household
}

fun Zone<HasRegionType>.generateHouseholdBuilder(
    id: Long,
    roadIndex: Long = -1L,
    lambda: MutableHousehold.() -> Unit,
): MutableHousehold {
    val builder = MutableHousehold(
        id = HouseholdId(id),
        seed = 42L,
    ) {
        surveyYear = 2024
        domCode = 1
        type = 1
        incomePerMonth = 0.euros
        economicStatus = EconomicStatus.MIDDLE
        location = roadIndex.toRoadPositionInZone(this@generateHouseholdBuilder).id
        householdNumber = -1
    }

    builder.apply(lambda)
    return builder
}

fun Zone<HasRegionType>.generateHousehold(
    id: Long,
    roadIndex: Long = -1L,
    lambda: MutableHousehold.() -> Unit = {},
): MutableHousehold = generateHouseholdBuilder(id, roadIndex, lambda)

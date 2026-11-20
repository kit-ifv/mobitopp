package edu.kit.ifv.application.steps
import edu.kit.ifv.core.modelsteps.Context
import edu.kit.ifv.core.modelsteps.resources.MutableRepository
import edu.kit.ifv.core.modelsteps.resources.Repository
import edu.kit.ifv.core.statemachine.Agent
import edu.kit.ifv.domain.shared.behavior.AttractivenessModel
import edu.kit.ifv.domain.shared.behavior.ChoiceModelModes
import edu.kit.ifv.domain.shared.behavior.ParkingPressureModel
import edu.kit.ifv.domain.shared.car.CarId
import edu.kit.ifv.domain.shared.data.household.HouseholdId
import edu.kit.ifv.domain.shared.data.person.PersonId
import edu.kit.ifv.domain.shared.datastructure.schedule.replanning.ReplanningStrategy
import edu.kit.ifv.domain.shared.enums.Mode
import edu.kit.ifv.domain.shared.location.ArrayBackedImpedance
import edu.kit.ifv.domain.shared.location.Impedance
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.road.LocatableGraph
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import edu.kit.ifv.domain.simulation.agent.DrtProviderMessage
import edu.kit.ifv.domain.simulation.agent.PersonMessage
import edu.kit.ifv.domain.simulation.behavior.availability.ModeAvailabilityModel
import edu.kit.ifv.domain.simulation.behavior.destinationchoice.DestinationChoiceCharacteristics
import edu.kit.ifv.domain.simulation.behavior.modechoice.ModeChoiceCharacteristics
import edu.kit.ifv.domain.simulation.data.drt.DrtProviderId
import edu.kit.ifv.domain.simulation.data.sharing.SharingProviderId
import edu.kit.ifv.domain.simulation.events.GenerateDestinationCharacteristics
import edu.kit.ifv.domain.simulation.events.GenerateModeCharacteristics
import edu.kit.ifv.mobitopp.discretechoice.models.FixedChoiceModel
import edu.kit.ifv.utils.CodePlan
import edu.kit.ifv.utils.Identifiable

private const val ERROR_OUTPUT_SIZE = 5 // TODO use in context requirements?

private fun reportList(elements: List<*>) = "Top $ERROR_OUTPUT_SIZE elements: ${elements.take(ERROR_OUTPUT_SIZE)}"

interface HasHouseholdRepo<M : H, out H : Identifiable<HouseholdId>> : Context {
    val householdRepository: Repository<H, HouseholdId>
        get() = mutableHouseholdRepository

    fun getHousehold(householdId: HouseholdId) = requireNotNull(
        householdRepository[householdId],
    ) {
        "Household referenced by id $householdId could not be found in ${householdRepository.name}: " +
            reportList(householdRepository.elements.map { it.id }.toList())
    }

    val mutableHouseholdRepository: MutableRepository<M, HouseholdId>

    fun getMutableHousehold(householdId: HouseholdId) = requireNotNull(
        mutableHouseholdRepository[householdId],
    ) {
        "Mutable household referenced by id $householdId could not be found in ${mutableHouseholdRepository.name}: " +
            reportList(mutableHouseholdRepository.elements.map { it.id }.toList())
    }
}

interface HasSharingProviderRepo<M : S, out S : Identifiable<SharingProviderId>> : Context {
    val sharingProviderRepository: Repository<S, SharingProviderId>
        get() = mutableSharingProviderRepository

    fun getSharingProvider(providerId: SharingProviderId) = requireNotNull(
        sharingProviderRepository[providerId],
    ) {
        "Sharing provider referenced by id $providerId could not be found in ${sharingProviderRepository.name}: " +
            reportList(sharingProviderRepository.elements.map { it.id }.toList())
    }

    val mutableSharingProviderRepository: MutableRepository<M, SharingProviderId>

    fun getMutableSharingProvider(providerId: SharingProviderId) = requireNotNull(
        mutableSharingProviderRepository[providerId],
    ) {
        "Mutable sharing provider referenced by id $providerId " +
            "could not be found in ${mutableSharingProviderRepository.name}: " +
            reportList(mutableSharingProviderRepository.elements.map { it.id }.toList())
    }
}

interface HasDrtProviderRepo<M : D, out D : Identifiable<DrtProviderId>> : Context {
    val drtProviderRepository: Repository<D, DrtProviderId>
        get() = mutableDrtProviderRepository

    fun getDrtProvider(providerId: DrtProviderId) = requireNotNull(
        drtProviderRepository[providerId],
    ) {
        "Drt provider referenced by id $providerId could not be found in ${drtProviderRepository.name}: " +
            reportList(drtProviderRepository.elements.map { it.id }.toList())
    }

    val mutableDrtProviderRepository: MutableRepository<M, DrtProviderId>

    fun getMutableDrtProvider(providerId: DrtProviderId) = requireNotNull(
        mutableDrtProviderRepository[providerId],
    ) {
        "Mutable Drt provider referenced by id $providerId " +
            "could not be found in ${mutableDrtProviderRepository.name}: " +
            reportList(mutableDrtProviderRepository.elements.map { it.id }.toList())
    }
}

interface HasPersonRepo<M : P, out P : Identifiable<PersonId>> : Context {
    val personRepository: Repository<P, PersonId>
        get() = mutablePersonRepository

    fun getPerson(personId: PersonId) = requireNotNull(personRepository[personId]) {
        "Person referenced by id $personId could not be found in ${personRepository.name}: " +
            reportList(personRepository.elements.map { it.id }.toList())
    }

    val mutablePersonRepository: MutableRepository<M, PersonId>

    fun getMutablePerson(personId: PersonId) = requireNotNull(
        mutablePersonRepository[personId],
    ) {
        "Mutable person referenced by id $personId could not be found in ${mutablePersonRepository.name}: " +
            reportList(mutablePersonRepository.elements.map { it.id }.toList())
    }
}

interface HasZoneRepo<M : Z, out Z : Identifiable<LocationId>> : Context {
    val zoneRepository: Repository<Z, LocationId>
        get() = mutableZoneRepository

    fun getZone(zoneId: LocationId) = requireNotNull(zoneRepository[zoneId]) {
        "Zone referenced id $zoneId could not be found in ${zoneRepository.name}: " +
            reportList(zoneRepository.elements.map { it.id }.toList())
    }

    fun getZone(zoneId: ZoneId) = requireNotNull(zoneRepository[zoneId.toLocationId()]) {
        "Zone referenced id $zoneId could not be found in ${zoneRepository.name}: " +
                reportList(zoneRepository.elements.map { it.id }.toList())
    }

    fun getZone(any: HasZoneCorrespondence) = getZone(any.zoneId)

    val mutableZoneRepository: MutableRepository<M, LocationId>

    fun getMutableZone(zoneId: LocationId) = requireNotNull(mutableZoneRepository[zoneId]) {
        "Mutable zone referenced id $zoneId could not be found in ${mutableZoneRepository.name}: " +
            reportList(mutableZoneRepository.elements.map { it.id }.toList())
    }
}

interface HasLocationRepo<M : P, out P : Identifiable<LocationId>> : Context {
    val locationRepository: Repository<M, LocationId>
        get() = mutableLocationRepository

    fun getLocation(id: LocationId) = requireNotNull(locationRepository[id]) {
        "Location referenced id $id could not be found in ${locationRepository.name}: " +
                reportList(locationRepository.elements.map { it.id }.toList())
    }

    val mutableLocationRepository: MutableRepository<M, LocationId>

    fun getMutableLocation(id: LocationId) = requireNotNull(mutableLocationRepository[id]) {
        "Mutable location referenced id $id could not be found in ${mutableLocationRepository.name}: " +
                reportList(mutableLocationRepository.elements.map { it.id }.toList())
    }
}

interface HasCarRepo<M : C, out C : Identifiable<CarId>> : Context {
    val carRepository: Repository<C, CarId>
        get() = mutableCarRepository

    fun getCar(carId: CarId) = requireNotNull(carRepository[carId]) {
        "Car referenced by id $carId could not be found in ${carRepository.name}: " +
            reportList(carRepository.elements.map { it.id }.toList())
    }

    val mutableCarRepository: MutableRepository<M, CarId>

    fun getMutableCar(carId: CarId) = requireNotNull(mutableCarRepository[carId]) {
        "Mutable car referenced by id $carId could not be found in ${mutableCarRepository.name}: " +
            reportList(mutableCarRepository.elements.map { it.id }.toList())
    }
}

interface HasPersonAgentRepo<M : P, out P> : Context where P : Identifiable<PersonId>, P : Agent<PersonMessage> {
    val personAgentRepository: Repository<P, PersonId>
        get() = mutablePersonAgentRepository

    fun getPersonAgent(personId: PersonId) = requireNotNull(
        personAgentRepository[personId],
    ) {
        "Person agent referenced by id $personId could not be found in ${personAgentRepository.name}: " +
            reportList(personAgentRepository.elements.map { it.id }.toList())
    }

    val mutablePersonAgentRepository: MutableRepository<M, PersonId>

    fun getMutablePersonAgent(personId: PersonId) = requireNotNull(
        mutablePersonAgentRepository[personId],
    ) {
        "Mutable person agent referenced by id $personId could not be found in ${mutablePersonAgentRepository.name}: " +
            reportList(mutablePersonAgentRepository.elements.map { it.id }.toList())
    }
}

// TODO SharingProividerAgent does not implement Agent interface
interface HasSharingProviderAgentRepo<M : S, out S> : Context where S : Identifiable<SharingProviderId> {
    val sharingProviderAgentRepository: Repository<S, SharingProviderId>
        get() = mutableSharingProviderAgentRepository

    fun getSharingProviderAgent(providerId: SharingProviderId) = requireNotNull(
        sharingProviderAgentRepository[providerId],
    ) {
        "Sharing provider agent referenced  by id $providerId " +
            "could not be found in ${sharingProviderAgentRepository.name}: " +
            reportList(sharingProviderAgentRepository.elements.map { it.id }.toList())
    }

    val mutableSharingProviderAgentRepository: MutableRepository<M, SharingProviderId>

    fun getMutableSharingProviderAgent(providerId: SharingProviderId) = requireNotNull(
        sharingProviderAgentRepository[providerId],
    ) {
        "Mutable sharing provider agent referenced  by id $providerId " +
            "could not be found in ${sharingProviderAgentRepository.name}: " +
            reportList(sharingProviderAgentRepository.elements.map { it.id }.toList())
    }
}

interface HasDrtProviderAgentRepo<M : D, out D> :
    Context where D : Identifiable<DrtProviderId>, D : Agent<DrtProviderMessage> {
    val drtProviderAgentRepository: Repository<D, DrtProviderId>
        get() = mutableDrtProviderAgentRepository

    fun getDrtProviderAgent(providerId: DrtProviderId) = requireNotNull(
        drtProviderAgentRepository[providerId],
    ) {
        "Drt provider agent referenced  by id $providerId could not be found in ${drtProviderAgentRepository.name}: " +
            reportList(drtProviderAgentRepository.elements.map { it.id }.toList())
    }

    val mutableDrtProviderAgentRepository: MutableRepository<M, DrtProviderId>

    fun getMutableDrtProviderAgent(providerId: DrtProviderId) = requireNotNull(
        drtProviderAgentRepository[providerId],
    ) {
        "Mutable drt provider agent referenced  by id $providerId " +
            "could not be found in ${drtProviderAgentRepository.name}: " +
            reportList(drtProviderAgentRepository.elements.map { it.id }.toList())
    }
}

interface HasImpedance : Context {
    val impedance: Impedance
}

interface HasArrayBackedImpedance :
    Context,
    HasImpedance {
    override val impedance: ArrayBackedImpedance
}

interface HasMutableArrayBackedImpedance :
    Context,
    HasArrayBackedImpedance {
    override var impedance: ArrayBackedImpedance
}

interface HasMutableImpedance :
    Context,
    HasImpedance {
    override var impedance: Impedance
}

interface HasModes : Context { // TODO modes are very common, maybe move to base context?
    val modes: CodePlan<Mode>
}

interface HasMutableRoadNetwork : Context {
    var roadNetwork: LocatableGraph
}

interface HasAttractivenessModel : Context {
    val attractiveness: AttractivenessModel
}

interface HasMutableAttractivenessModel : HasAttractivenessModel {
    override var attractiveness: AttractivenessModel
}

interface HasDestinationChoiceModel : Context {
    val destinationChoiceModel: FixedChoiceModel<LocationId, DestinationChoiceCharacteristics>
}

interface HasMutableDestinationChoiceModel : HasDestinationChoiceModel {
    override var destinationChoiceModel: FixedChoiceModel<LocationId, DestinationChoiceCharacteristics>
}

interface HasModeChoiceModel : Context {
    val modeChoiceModel: FixedChoiceModel<Mode, ModeChoiceCharacteristics>
}

interface HasChoiceModelModes : Context {
    val choiceModelModes: ChoiceModelModes
}

interface HasMutableModeAvailabilityModel :
    Context,
    HasModeAvailabilityModel {
    override var modeAvailability: ModeAvailabilityModel
}

interface HasModeAvailabilityModel {
    val modeAvailability: ModeAvailabilityModel
}

interface HasSpawnDestinationCharacteristics : Context {
    val spawnDestinationCharacteristics: GenerateDestinationCharacteristics<DestinationChoiceCharacteristics>
}

interface HasSpawnModeCharacteristics : Context {
    val spawnModeCharacteristics: GenerateModeCharacteristics<ModeChoiceCharacteristics>
}

interface HasReplanningStrategy : Context {
    val replanningStrategy: ReplanningStrategy // = ReplanningStrategy.SHIFT
}

interface HasParkingPressureModel : Context {
    var parkingPressure: ParkingPressureModel
}

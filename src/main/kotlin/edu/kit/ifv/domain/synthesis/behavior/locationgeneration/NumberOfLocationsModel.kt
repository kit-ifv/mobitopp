package edu.kit.ifv.domain.synthesis.behavior.locationgeneration

import edu.kit.ifv.domain.shared.behavior.AttractivenessModel
import edu.kit.ifv.domain.shared.enums.ActivityType
import edu.kit.ifv.domain.shared.location.zone.Zone
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.utils.csv.DefaultCsvReader
import edu.kit.ifv.utils.random.getGaussian
import java.nio.file.Path
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * A model to determine the number of locations (POIs) per zone and purpose.
 */
fun interface NumberOfLocationsModel<in ZONE, in P> {

    /**
     * Returns a list location sizes. The size of the produced list must match the result of [amount].
     * By default, all returned sizes (attractivities) are the average attractivity as defined by:
     * [averageAttractivityPerLocation].
     *
     * @return a list of sizes/attractivities, one value per [purpose]-location in the given [zone]
     */
    fun locationAttractivities(zone: ZONE, purpose: P): List<Double> {
        val averageAttractivity = averageAttractivityPerLocation(zone, purpose)
        return List(amount(zone, purpose)) { averageAttractivity }
    }

    /**
     * Computes the amount of opportunities/POIs/locations per [zone] and [purpose].
     * Defined by interface implementation.
     */
    fun amount(zone: ZONE, purpose: P): Int

    /**
     * Average attractivity of opportunities of [purpose] in [zone].
     * Defaults to 1 for uniform selection if model does not implement/use attractivity.
     *
     * See also: [edu.kit.ifv.domain.shared.location.OpportunityLocation.attractivity].
     */
    fun averageAttractivityPerLocation(zone: ZONE, purpose: P): Double = 1.0

    companion object {
        /** A constant number of locations in every zone. */
        fun constant(perZone: Int) = NumberOfLocationsModel<Any?, Any?> { _, _ -> perZone }

        /**
         * Compute number of locations based on zone attractiveness and average attractiveness per zone:
         * amount of locations = the zones purpose-specific attractiveness divided by the average size.
         *
         * All locations receive average attractivity.
         *
         * At least one location in attractive zones. The attractiveness of the zone is shared equally by its locations.
         */
        fun fromUniformAttractiveness(
            model: AttractivenessModel,
            averageSize: (ActivityType) -> Double = { 1.0 },
        ): NumberOfLocationsModel<Zone<*>, ActivityType> = ByAttractivenessUniformSize(model, averageSize)

        /**
         * Compute number of locations based on zone attractiveness and average attractiveness per zone:
         * amount of locations = the zones purpose-specific attractiveness divided by the average size.
         *
         * The locations get different attractivities: each location draws a size `exp(stdDev * N(0, 1))` from a
         * log-normal distribution with logarithmic standard deviation [stdDev], and the sizes are scaled so that they
         * sum up to the zone attractivity. `stdDev = 0` gives all locations the same attractivity, as
         * [fromUniformAttractiveness].
         *
         * Produces at least one location in attractive zones.
         *
         * Random numbers: [zoneRandomProvider] must return the same generator for a zone on every call, e.g.
         * `SeededProvider.provideFor(zone)`. Each request of [locationAttractivities] takes one number of it, which
         * seeds the generator of the sizes.
         */
        fun <Z> fromLogNormalAttractiveness(
            model: AttractivenessModel,
            averageSize: (ActivityType) -> Double = { 1.0 },
            stdDev: Double = DEFAULT_LOG_NORMAL_STD_DEV,
            zoneRandomProvider: (Zone<Z>) -> Random,
        ): NumberOfLocationsModel<Zone<Z>, ActivityType> =
            ByAttractivenessScaledLogNormalSize(model, averageSize, stdDev, zoneRandomProvider)

        /** Number of locations per zone read from a CSV file; zones not listed get none. */
        fun fromCsv(file: Path, zoneColumn: String, countColumn: String): NumberOfLocationsModel<Zone<*>, Any?> {
            val counts = DefaultCsvReader(file).rows()
                .associate { ZoneId(it(zoneColumn).toLong()) to it(countColumn).toInt() }
            return NumberOfLocationsModel { zone, _ -> counts[zone.zoneId] ?: 0 }
        }
    }
}

private open class ByAttractivenessUniformSize<Z>(
    private val model: AttractivenessModel,
    private val averageSize: (ActivityType) -> Double = { 1.0 },
) : NumberOfLocationsModel<Zone<Z>, ActivityType> {
    protected fun attractiveness(zone: Zone<Z>, activityType: ActivityType) =
        model.attractivenessFor(zone.id, activityType).value

    override fun amount(zone: Zone<Z>, purpose: ActivityType): Int {
        // TODO for external zones only generate at centroid as in legacy mobitopp?
        val attractiveness = attractiveness(zone, purpose)
        return if (attractiveness <= 0.0) 0 else max(1, (attractiveness / averageSize(purpose)).roundToInt())
    }

    override fun averageAttractivityPerLocation(zone: Zone<Z>, purpose: ActivityType): Double {
        val amount = amount(zone, purpose)
        return if (amount == 0) 0.0 else attractiveness(zone, purpose) / amount
    }
}

private class ByAttractivenessScaledLogNormalSize<Z>(
    model: AttractivenessModel,
    averageSize: (ActivityType) -> Double = { 1.0 },
    private val stdDev: Double = DEFAULT_LOG_NORMAL_STD_DEV,
    private val zoneRandomProvider: (Zone<Z>) -> Random,
) : ByAttractivenessUniformSize<Z>(model, averageSize) {

    init {
        require(stdDev >= 0.0) { "The standard deviation of the location sizes must not be negative: $stdDev" }
    }

    override fun locationAttractivities(zone: Zone<Z>, purpose: ActivityType): List<Double> {
        // one number of the zone generator seeds the generator of this zone and purpose; it is drawn for every
        // request, so the number of random numbers taken from the zone generator does not depend on the attractivity
        val zoneRandom = zoneRandomProvider(zone)
        val random = Random(synchronized(zoneRandom) { zoneRandom.nextLong() })

        val amount = amount(zone, purpose)
        val totalAttractiveness = attractiveness(zone, purpose)
        if (amount <= 1) {
            return List(amount) { totalAttractiveness }
        }

        // log-normal sizes, scaled to sum up to the zone attractivity
        val sizes = List(amount) { exp(stdDev * random.getGaussian()) }
        val scale = totalAttractiveness / sizes.sum()
        return sizes.map { it * scale }
    }
}

private const val DEFAULT_LOG_NORMAL_STD_DEV = 0.25

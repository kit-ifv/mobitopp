package edu.kit.ifv.application.steps.parser.csv

import edu.kit.ifv.core.modelsteps.resources.CachedBinaryResource
import edu.kit.ifv.core.modelsteps.resources.MutableRepository
import edu.kit.ifv.core.modelsteps.resources.Resource
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.simulation.parser.binary.BinaryLocationReader
import edu.kit.ifv.domain.simulation.parser.binary.BinaryLocationWriter
import kotlin.io.path.exists

/**
 * Keeps the locations created while parsing [resource] when it is read from its binary cache.
 *
 * Files without location ids (legacy household or fixed destination files) create a new location per row and add
 * it to the location repository while parsing. The binary cache only stores the location ids, so reading the cache
 * would reference locations that do not exist. This resource caches the created locations in a companion file of
 * the cache and adds them to [locations] again when the cache is read.
 *
 * The elements are loaded once.
 */
class CachedCreatedLocations<E>(
    private val resource: CachedBinaryResource<E>,
    private val locations: MutableRepository<StandardLocation, LocationId>,
    private val locationReader: BinaryLocationReader,
) : Resource<E> by resource {

    private val file = resource.companionCacheFile("locations")

    private val loaded: List<E> by lazy {
        if (resource.isReadFromCache) {
            val elements = resource.elements.toList()
            require(file.exists() && locationReader.checksum(file) == resource.sourceChecksum) {
                "The binary cache of ${resource.source} has no valid cache of its created locations $file " +
                    "(e.g. written by an older version), delete the cache file to read the source again."
            }
            // files with location ids create no locations; then the location repository may already be sealed
            val created = locationReader.fromBinary(file).toList()
            if (created.isNotEmpty()) locations.addElements("Add cached locations of ${resource.name}", created)
            elements
        } else {
            val before = locations.elements.map { it.id }.toSet()
            val elements = resource.elements.toList()
            val created = locations.elements.filter { it.id !in before }.toList()
            BinaryLocationWriter.toBinary(file, created, checksum = resource.sourceChecksum)
            elements
        }
    }

    override val elements: Sequence<E> get() = loaded.asSequence()
}

/**
 * Wraps the resource in [CachedCreatedLocations] if it is read from a binary cache, so the locations its parser
 * creates are restored with the cache.
 */
fun <E> Resource<E>.cachingCreatedLocations(
    locations: MutableRepository<StandardLocation, LocationId>,
    locationReader: BinaryLocationReader,
): Resource<E> = (this as? CachedBinaryResource<E>)?.let { CachedCreatedLocations(it, locations, locationReader) }
    ?: this

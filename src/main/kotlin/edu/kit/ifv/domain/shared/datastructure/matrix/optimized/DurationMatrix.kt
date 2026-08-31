package edu.kit.ifv.domain.shared.datastructure.matrix.optimized
import edu.kit.ifv.domain.shared.datastructure.matrix.ZoneIdMatrix
import edu.kit.ifv.domain.shared.enums.ZoneClassification
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.zone.DurationZoneMetric
import edu.kit.ifv.domain.shared.location.zone.ZoneId
import edu.kit.ifv.domain.shared.location.zone.attributes.HasZoneCorrespondence
import kotlin.time.Duration

class DurationMatrix(private val translatedMatrix: ZoneIdMatrix, private val converter: DoubleToDuration) :
    DurationZoneMetric {
    operator fun get(row: HasZoneCorrespondence, column: HasZoneCorrespondence): Duration = converter.from(translatedMatrix[row, column])

    override fun evaluate(origin: LocationId, destination: LocationId): Duration = this[origin, destination]
}

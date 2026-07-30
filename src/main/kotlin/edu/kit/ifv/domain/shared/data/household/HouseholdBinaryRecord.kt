package edu.kit.ifv.domain.shared.data.household
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.utils.binary.BinaryWritable
import java.io.DataOutputStream

data class HouseholdBinaryRecord(
    val id: Long,
    val householdNumber: Long,
    val surveyYear: Int,
    val domCode: Int,
    val type: Int,
    val incomePerMonth: Double,
    val economicStatusCode: Int,
    val location: LocationId,
) : BinaryWritable {
    override fun writeTo(outStream: DataOutputStream) {
        outStream.run {
            writeLong(id)
            writeLong(householdNumber)
            writeInt(surveyYear)
            writeInt(domCode)
            writeInt(type)
            writeDouble(incomePerMonth)
            writeInt(economicStatusCode)
            writeLong(location.value)
        }
    }
}

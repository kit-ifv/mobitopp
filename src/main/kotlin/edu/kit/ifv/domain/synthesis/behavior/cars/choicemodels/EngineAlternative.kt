package edu.kit.ifv.domain.synthesis.behavior.cars.choicemodels
import edu.kit.ifv.domain.shared.enums.areatype.SizebasedRegiostarClassification
import edu.kit.ifv.domain.shared.enums.person.Employment
import edu.kit.ifv.domain.shared.enums.person.Sex
import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.synthesis.attributes.household.HasNumberOfCars
import edu.kit.ifv.domain.synthesis.attributes.household.MinimumHouseholdAttributes
import edu.kit.ifv.domain.synthesis.attributes.person.MaximumPersonAttributes
import edu.kit.ifv.domain.synthesis.behavior.MinimalistHousehold
import edu.kit.ifv.units.Distance

data class EngineAlternative(
    val workDistance: Distance,
    val educationDistance: Distance,
    val sex: Sex,
    val employment: Employment,
    val age: Int,
    val householdNumberOfCars: Int,
    val householdSize: Int,
    val regionType: SizebasedRegiostarClassification,
    val isWorking: Boolean,
    val isParttime: Boolean,
    val isHomekeeper: Boolean,
    val isStudentTertiary: Boolean,
    val isStudentSecondary: Boolean,
    val isEducationEmployment: Boolean,
    val isUnemployed: Boolean,
    val isRetired: Boolean,

) {

    companion object {
        fun <X> fromHousehold(
            resolveLocation: (LocationId) -> StandardLocation,
            person: MaximumPersonAttributes,
            household: MinimalistHousehold<X, MaximumPersonAttributes>,
        ): EngineAlternative where X : MinimumHouseholdAttributes, X : HasNumberOfCars {
            val employment: Employment = person.employment
            return EngineAlternative(
                workDistance = person.distanceWork,
                educationDistance = person.distanceEducation,
                sex = person.sex,
                employment = employment,
                age = person.age,
                householdNumberOfCars = household.attributes.amountOfCars,
                householdSize = household.size,
                regionType = resolveLocation(household.attributes.location).attributes.sizebasedRegiostarClassification,
                isWorking = employment == Employment.FULLTIME,
                isParttime = employment == Employment.PARTTIME,
                isHomekeeper = employment == Employment.HOMEKEEPER,
                isStudentTertiary = employment == Employment.STUDENT_TERTIARY,
                isStudentSecondary = employment == Employment.STUDENT_SECONDARY,
                isEducationEmployment = employment == Employment.EDUCATION,
                isUnemployed = employment == Employment.UNEMPLOYED,
                isRetired = employment == Employment.RETIRED,
            )
        }
    }
}

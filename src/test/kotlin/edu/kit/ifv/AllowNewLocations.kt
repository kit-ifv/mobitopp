package edu.kit.ifv

import edu.kit.ifv.core.modelsteps.LOCATION_ID_GENERATOR
import org.junit.jupiter.api.extension.AfterEachCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext

/**
 * Allows new location ids during each test, for tests that call location generators directly instead of through a
 * synthesis step with `LocationId.withNewLocations`. Use with `@ExtendWith(AllowNewLocations::class)`.
 */
class AllowNewLocations :
    BeforeEachCallback,
    AfterEachCallback {
    private val namespace = ExtensionContext.Namespace.create(AllowNewLocations::class.java)

    override fun beforeEach(context: ExtensionContext) {
        context.getStore(namespace).put(ALLOWED_BEFORE, LOCATION_ID_GENERATOR.newLocationsAllowed)
        LOCATION_ID_GENERATOR.allowNewLocations()
    }

    override fun afterEach(context: ExtensionContext) {
        val allowedBefore = context.getStore(namespace).get(ALLOWED_BEFORE) as Boolean
        if (!allowedBefore) LOCATION_ID_GENERATOR.forbidNewLocations()
    }

    private companion object {
        const val ALLOWED_BEFORE = "allowedBefore"
    }
}

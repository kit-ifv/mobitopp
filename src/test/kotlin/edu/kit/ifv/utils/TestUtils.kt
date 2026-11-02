package edu.kit.ifv.utils

import edu.kit.ifv.domain.shared.location.LocationId
import edu.kit.ifv.domain.shared.location.StandardLocation
import edu.kit.ifv.domain.shared.location.toLocationId
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.asserter

/**
 * Four example locations for testing
 */

val START = 1.toLocationId()
val OTHER = 2.toLocationId()
val THIRD = 3.toLocationId()
val FOURTH = 4.toLocationId()

val START_REF = StandardLocation.createTestLocation(START)
val OTHER_REF = StandardLocation.createTestLocation(OTHER)
val THIRD_REF = StandardLocation.createTestLocation(THIRD)
val FOURTH_REF = StandardLocation.createTestLocation(FOURTH)

internal fun messagePrefix(message: String?) = if (message == null) "" else "$message. "

fun assertNotContains(
    charSequence: CharSequence,
    other: CharSequence,
    ignoreCase: Boolean = false,
    message: String? = null,
) {
    asserter.assertTrue(
        {
            messagePrefix(message) +
                "Expected the char sequence not to contain the substring.\n" +
                "CharSequence <$charSequence>, substring <$other>, ignoreCase <$ignoreCase>."
        },
        !charSequence.contains(other, ignoreCase),
    )
}

fun assertEmpty(charSequence: CharSequence, message: String? = null) {
    asserter.assertTrue(
        {
            messagePrefix(message) +
                "Expected the char sequence to be empty.\n" +
                "CharSequence <$charSequence>."
        },
        charSequence.isEmpty(),
    )
}

fun <T> assertNotContains(collection: Collection<T>, element: T, message: String? = null) {
    asserter.assertTrue(
        {
            messagePrefix(message) +
                "Expected the collection not to contain the element.\n" +
                "Collection <$collection>, element <$element>."
        },
        !collection.contains(element),
    )
}

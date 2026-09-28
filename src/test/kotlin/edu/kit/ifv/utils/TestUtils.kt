package edu.kit.ifv.utils

import edu.kit.ifv.domain.shared.location.StandardLocation
import kotlin.test.asserter

/**
 * Four example locations for testing
 */
val START_REF = StandardLocation.createTestLocation(1)
val OTHER_REF = StandardLocation.createTestLocation(2)
val THIRD_REF = StandardLocation.createTestLocation(3)
val FOURTH_REF = StandardLocation.createTestLocation(4)

val START = START_REF.id
val OTHER = OTHER_REF.id
val THIRD = THIRD_REF.id
val FOURTH = FOURTH_REF.id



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

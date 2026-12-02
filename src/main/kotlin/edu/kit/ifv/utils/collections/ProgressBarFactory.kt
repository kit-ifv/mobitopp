package edu.kit.ifv.utils.collections
import me.tongfei.progressbar.DelegatingProgressBarConsumer
import me.tongfei.progressbar.ProgressBar
import me.tongfei.progressbar.ProgressBarBuilder
import me.tongfei.progressbar.ProgressBarStyle
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private var muteProgressbar = false
// TODO check if still needed

fun muteProgressBars() {
    muteProgressbar = true
}

fun unmuteProgressBars() {
    muteProgressbar = false
}

/** How progress bars are printed. */
enum class ProgressBarOutput {
    /** The bar is redrawn in the last console line; for terminals and IDE consoles. */
    INTERACTIVE,

    /**
     * Every update is printed as a new line, at most every [ProgressBarSettings.lineInterval]; for consoles that cannot
     * overwrite the last line, e.g. CI logs of Jenkins or GitLab, which would otherwise get a new line every 250 ms.
     */
    LINES,
}

/**
 * Settings of all progress bars created by [defaultProgressBarBuilder]. Change them before the progress bars are
 * created, e.g. at the start of `main`.
 *
 * The output is [ProgressBarOutput.LINES] if the system property or environment variable `mobitopp.progressbar` /
 * `MOBITOPP_PROGRESSBAR` is `lines`, or if neither is set and the program runs on a CI server (environment variables
 * `CI`, `JENKINS_URL` or `BUILD_NUMBER`); otherwise [ProgressBarOutput.INTERACTIVE].
 */
object ProgressBarSettings {
    /** Style of the bar; ASCII by default, as not every console renders the unicode bars. */
    var style: ProgressBarStyle = ProgressBarStyle.ASCII

    private const val PROPERTY = "mobitopp.progressbar"
    private const val ENVIRONMENT_VARIABLE = "MOBITOPP_PROGRESSBAR"

    // declared before output, which uses it during initialization
    private val CI_VARIABLES = listOf("CI", "JENKINS_URL", "BUILD_NUMBER")

    var output: ProgressBarOutput = detectOutput()

    /** Update interval of [ProgressBarOutput.INTERACTIVE]. */
    var interactiveInterval: Duration = 250.milliseconds

    /** Minimum time between two lines of [ProgressBarOutput.LINES]; the final state is always printed. */
    var lineInterval: Duration = 30.seconds

    /** Maximum length of a rendered progress bar line. */
    var maxRenderedLength: Int = 120

    internal fun detectOutput(
        configured: String? = System.getProperty(PROPERTY) ?: System.getenv(ENVIRONMENT_VARIABLE),
        environment: (String) -> String? = System::getenv,
    ): ProgressBarOutput = when {
        configured != null -> ProgressBarOutput.valueOf(configured.trim().uppercase())
        CI_VARIABLES.any { !environment(it).isNullOrEmpty() } -> ProgressBarOutput.LINES
        else -> ProgressBarOutput.INTERACTIVE
    }
}

fun <S, T> S.addProgressBar(
    label: String,
    expectedCount: Long,
    visible: Boolean = true,
): Iterator<T> where S : Sequence<T> = if (!muteProgressbar and
    visible
) {
    val pbb = defaultProgressBarBuilder(label, expectedCount)
    ProgressBar.wrap(this.iterator(), pbb)
} else {
    this.iterator()
}

/**
 * This sequence with a progress bar that shows [message] of the element being processed next to the bar, e.g. the
 * simulation time of a time step. The bar counts an element as done when the next one is requested, and is closed
 * when the sequence is exhausted.
 */
fun <T> Sequence<T>.withProgressBar(
    label: String,
    expectedCount: Long,
    visible: Boolean = true,
    message: (T) -> String,
): Sequence<T> = if (!muteProgressbar && visible) {
    val elements = this
    sequence {
        standardProgressBar(label, expectedCount).use { bar ->
            elements.forEach { element ->
                bar.extraMessage = message(element)
                yield(element)
                bar.step()
            }
        }
    }
} else {
    this
}

fun standardProgressBar(label: String, expectedCount: Number) = defaultProgressBarBuilder(label, expectedCount).build()
fun <T> Collection<T>.addProgressBar(label: String, visible: Boolean = true) = this.addProgressBar(label, size, visible)
fun <T> Iterable<T>.addProgressBar(label: String, expectedCount: Int, visible: Boolean = true) =
    this.addProgressBar(label, expectedCount.toLong(), visible)
fun <T> Iterable<T>.addProgressBar(label: String, expectedCount: Long, visible: Boolean = true): Iterable<T> =
    if (!muteProgressbar && visible) {
        val pbb = defaultProgressBarBuilder(label, expectedCount)
        ProgressBar.wrap(this, pbb)
    } else {
        this
    }

/** A progress bar builder with the [ProgressBarSettings]. */
fun defaultProgressBarBuilder(label: String, expectedCount: Number): ProgressBarBuilder = ProgressBarBuilder()
    .setMaxRenderedLength(ProgressBarSettings.maxRenderedLength)
    .setStyle(ProgressBarSettings.style)
    .setTaskName(label)
    .setInitialMax(expectedCount.toLong())
    .apply {
        when (ProgressBarSettings.output) {
            ProgressBarOutput.INTERACTIVE ->
                setUpdateIntervalMillis(ProgressBarSettings.interactiveInterval.inWholeMilliseconds.toInt())

            ProgressBarOutput.LINES -> {
                setUpdateIntervalMillis(ProgressBarSettings.lineInterval.inWholeMilliseconds.toInt())
                setConsumer(DelegatingProgressBarConsumer(::println, ProgressBarSettings.maxRenderedLength))
            }
        }
    }

fun ProgressBar.stepBy(n: Int): ProgressBar = stepBy(n.toLong())

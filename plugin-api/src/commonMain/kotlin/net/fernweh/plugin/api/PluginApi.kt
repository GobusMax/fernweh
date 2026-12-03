package net.fernweh.plugin.api

/** The plugin API level this host implements; plugins declare the range of levels they work with. */
public const val PLUGIN_API_LEVEL: Int = 1

/**
 * Marks first-party escape hatches that are not part of the stable plugin contract and may change
 * in any release. They are excluded from the recorded ABI.
 */
@RequiresOptIn(
    message = "Internal to first-party plugins; not part of the stable plugin API.",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.TYPEALIAS)
public annotation class InternalPluginApi

/**
 * The trail-analysis extension point (v1) is new: it may still change before a second plugin uses
 * it (docs/adr/0002-plugin-api.md, stability policy).
 */
@RequiresOptIn(message = "Trail analysis v1 is experimental.", level = RequiresOptIn.Level.ERROR)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY)
public annotation class ExperimentalTrailAnalysis

/** A plugin as the host's registry knows it: its [descriptor] first, its work only when asked. */
public interface FernwehPlugin {
    public val descriptor: PluginDescriptor

    /**
     * A new trail analysis, if the descriptor contributes one. The host keeps it while the plugin
     * is on, and asks for a new one when the user turns the plugin on again after failures.
     */
    @ExperimentalTrailAnalysis
    public fun trailAnalysis(): TrailAnalysisV1? = null
}

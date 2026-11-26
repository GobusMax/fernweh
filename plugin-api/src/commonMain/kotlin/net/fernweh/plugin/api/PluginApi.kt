package net.fernweh.plugin.api

/** The plugin API level this host implements; plugins declare the range of levels they work with. */
public const val PLUGIN_API_LEVEL: Int = 0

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

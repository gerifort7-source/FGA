package io.github.fate_grand_automata.football

import android.content.Context
import io.github.fate_grand_automata.imaging.DroidCvPattern
import io.github.fate_grand_automata.imaging.FootballControlTemplate
import io.github.fate_grand_automata.imaging.FootballObjectKind
import io.github.fate_grand_automata.imaging.FootballObjectTemplate
import io.github.fate_grand_automata.imaging.FootballScreenSignalKind
import io.github.fate_grand_automata.imaging.FootballScreenSignalTemplate
import io.github.lib_automata.ColorManager
import io.github.lib_automata.Pattern
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class LoadedFootballProfile(
    val mode: FootballMode,
    val pitch: PitchBounds,
    val attackDirection: AttackDirection,
    val penaltyArea: NormalizedBounds,
    val preferredGoalZone: NormalizedBounds?,
    val virtualJoystick: VirtualJoystickProfile,
    val controls: List<FootballControlTemplate>,
    val objects: List<FootballObjectTemplate>,
    val signals: List<FootballScreenSignalTemplate>,
    val patterns: List<Pattern>
) : Closeable {
    override fun close() = patterns.forEach(Pattern::close)
}

/**
 * Installs a user-calibrated ZIP profile and loads its image templates.
 *
 * The profile is deliberately user-specific: FC Mobile button layout, camera scale,
 * team kits and player sprites vary. No guessed template or screen coordinate is shipped.
 */
object FootballAutopilotProfileRepository {
    private const val PROFILE_DIRECTORY = "fc-mobile-profile"
    private const val PROFILE_FILE = "profile.json"
    private const val MAX_EXTRACTED_BYTES = 60L * 1024L * 1024L
    private const val MAX_ENTRIES = 100

    private val requiredControls = setOf(
        ControlTarget.PASS_BUTTON,
        ControlTarget.THROUGH_BALL_BUTTON,
        ControlTarget.CLEAR_BALL_BUTTON,
        ControlTarget.SPRINT_BUTTON
    )
    private val requiredObjects = setOf(
        FootballObjectKind.BALL,
        FootballObjectKind.CONTROLLED_PLAYER,
        FootballObjectKind.TEAMMATE,
        FootballObjectKind.OPPONENT
    )
    // Set-piece and pause/result templates are optional. Missing templates fail closed:
    // a phase is actionable only when its matching signal is actually installed and detected.
    private val requiredSignals = emptySet<FootballScreenSignalKind>()

    fun isInstalled(context: Context): Boolean =
        File(context.filesDir, "$PROFILE_DIRECTORY/$PROFILE_FILE").isFile

    fun install(context: Context, input: InputStream) {
        val root = File(context.filesDir, PROFILE_DIRECTORY)
        val staging = File(context.filesDir, "$PROFILE_DIRECTORY-staging")
        staging.deleteRecursively()
        check(staging.mkdirs() || staging.isDirectory) { "Cannot create profile staging directory" }

        var extractedBytes = 0L
        var entries = 0
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries++
                    require(entries <= MAX_ENTRIES) { "Profile contains too many files" }
                    val target = File(staging, entry.name).canonicalFile
                    val base = staging.canonicalFile
                    require(target.path.startsWith(base.path + File.separator) || target == base) {
                        "Profile contains an unsafe path"
                    }
                    if (entry.isDirectory) {
                        check(target.mkdirs() || target.isDirectory) { "Cannot create profile directory" }
                    } else {
                        val parent = requireNotNull(target.parentFile) { "Invalid profile file path" }
                        check(parent.mkdirs() || parent.isDirectory) { "Cannot create profile folder" }
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                extractedBytes += count
                                require(extractedBytes <= MAX_EXTRACTED_BYTES) {
                                    "Expanded profile is too large"
                                }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }

            val manifest = File(staging, PROFILE_FILE)
            require(manifest.isFile) { "ZIP must contain profile.json at its root" }
            validateManifest(manifest, staging)
            root.deleteRecursively()
            check(staging.renameTo(root)) { "Cannot activate the installed profile" }
        } catch (error: Throwable) {
            staging.deleteRecursively()
            throw error
        }
    }

    fun load(
        context: Context,
        colorManager: ColorManager,
        modeOverride: FootballMode? = null
    ): LoadedFootballProfile {
        val root = File(context.filesDir, PROFILE_DIRECTORY)
        val manifest = File(root, PROFILE_FILE)
        require(manifest.isFile) { "Import a calibrated FC Mobile profile first" }

        val json = JSONObject(manifest.readText())
        validateManifest(manifest, root)
        val patterns = mutableListOf<Pattern>()
        try {
            fun pattern(path: String, tag: String): Pattern {
                val file = safeFile(root, path)
                return file.inputStream().use { input ->
                    DroidCvPattern(input, colorManager.isColor, tag).also(patterns::add)
                }
            }

            val controls = json.getJSONArray("controls").objects().map { item ->
                val arrows = mutableMapOf<SwipeDirection, Pattern>()
                val arrowJson = item.optJSONObject("arrows")
                if (arrowJson != null) {
                    val keys = arrowJson.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val direction = enumValueOf<SwipeDirection>(key)
                        arrows[direction] = pattern(arrowJson.getString(key), "fc-arrow:$direction")
                    }
                }
                FootballControlTemplate(
                    target = enumValueOf(item.getString("target")),
                    button = pattern(item.getString("image"), "fc-control:${item.getString("target")}"),
                    arrowTemplates = arrows,
                    minimumSimilarity = item.optDouble("threshold", 0.82)
                )
            }

            val objects = json.getJSONArray("objects").objects().map { item ->
                FootballObjectTemplate(
                    kind = enumValueOf(item.getString("kind")),
                    pattern = pattern(item.getString("image"), "fc-object:${item.getString("kind")}"),
                    minimumSimilarity = item.optDouble("threshold", 0.84)
                )
            }

            val signals = json.getJSONArray("signals").objects().map { item ->
                FootballScreenSignalTemplate(
                    kind = enumValueOf(item.getString("kind")),
                    pattern = pattern(item.getString("image"), "fc-signal:${item.getString("kind")}"),
                    minimumSimilarity = item.optDouble("threshold", 0.84)
                )
            }

            val pitchJson = json.getJSONObject("pitch")
            val pitch = PitchBounds(
                left = pitchJson.getDouble("left"),
                top = pitchJson.getDouble("top"),
                right = pitchJson.getDouble("right"),
                bottom = pitchJson.getDouble("bottom")
            )
            val penaltyArea = parseBounds(json.getJSONObject("penaltyArea"))
            val preferredGoalZone = json.optJSONObject("preferredGoalZone")?.let(::parseBounds)
            val virtualJoystick = parseVirtualJoystick(json.optJSONObject("virtualJoystick"))

            return LoadedFootballProfile(
                mode = modeOverride ?: enumValueOf(json.optString("mode", FootballMode.HEAD_TO_HEAD.name)),
                pitch = pitch,
                attackDirection = enumValueOf(json.getString("attackDirection")),
                penaltyArea = penaltyArea,
                preferredGoalZone = preferredGoalZone,
                virtualJoystick = virtualJoystick,
                controls = controls,
                objects = objects,
                signals = signals,
                patterns = patterns.toList()
            )
        } catch (error: Throwable) {
            patterns.forEach(Pattern::close)
            throw error
        }
    }

    private fun validateManifest(manifest: File, root: File) {
        val json = JSONObject(manifest.readText())
        require(json.optInt("version") == 1) { "Unsupported FC Mobile profile version" }
        val controls = json.getJSONArray("controls").objects()
        val controlTargets = controls.map { enumValueOf<ControlTarget>(it.getString("target")) }.toSet()
        require(controlTargets.containsAll(requiredControls)) {
            "Profile is missing one or more required gameplay controls"
        }

        val joystick = parseVirtualJoystick(json.optJSONObject("virtualJoystick"))
        if (joystick.mode == VirtualJoystickMode.FIXED) {
            require(ControlTarget.VIRTUAL_JOYSTICK in controlTargets) {
                "Fixed joystick mode requires a joystick-base template"
            }
        }

        val objectTemplates = json.getJSONArray("objects").objects()
        val objectKinds = objectTemplates.map { enumValueOf<FootballObjectKind>(it.getString("kind")) }.toSet()
        require(objectKinds.containsAll(requiredObjects)) {
            "Profile must include ball, controlled player, teammate and opponent templates"
        }

        val signalTemplates = json.getJSONArray("signals").objects()
        val signalKinds = signalTemplates.map {
            enumValueOf<FootballScreenSignalKind>(it.getString("kind"))
        }.toSet()
        require(signalKinds.containsAll(requiredSignals)) {
            "Profile is missing required match-state templates"
        }

        controls.forEach { item ->
            checkImage(root, item.getString("image"))
            val threshold = item.optDouble("threshold", 0.82)
            require(threshold in 0.0..1.0) { "Control threshold must be in [0, 1]" }
            item.optJSONObject("arrows")?.let { arrows ->
                val keys = arrows.keys()
                while (keys.hasNext()) checkImage(root, arrows.getString(keys.next()))
            }
        }
        objectTemplates.forEach { checkImage(root, it.getString("image")) }
        signalTemplates.forEach { checkImage(root, it.getString("image")) }

        parseBounds(json.getJSONObject("pitch"))
        parseBounds(json.getJSONObject("penaltyArea"))
        json.optJSONObject("preferredGoalZone")?.let(::parseBounds)
        enumValueOf<AttackDirection>(json.getString("attackDirection"))
        enumValueOf<FootballMode>(json.optString("mode", FootballMode.HEAD_TO_HEAD.name))
    }

    private fun parseVirtualJoystick(json: JSONObject?): VirtualJoystickProfile {
        val value = json ?: JSONObject()
        return VirtualJoystickProfile(
            mode = enumValueOf(value.optString("mode", VirtualJoystickMode.FLOATING.name)),
            anchorX = value.optDouble("anchorX", 0.15),
            anchorY = value.optDouble("anchorY", 0.76),
            radiusX = value.optDouble("radiusX", 0.04),
            radiusY = value.optDouble("radiusY", 0.08),
            moveDurationMs = value.optLong("moveDurationMs", 600L)
        )
    }

    private fun parseBounds(json: JSONObject) = NormalizedBounds(
        json.getDouble("left"),
        json.getDouble("top"),
        json.getDouble("right"),
        json.getDouble("bottom")
    )

    private fun checkImage(root: File, relativePath: String) {
        require(relativePath.lowercase().endsWith(".png")) { "Templates must be PNG images" }
        require(safeFile(root, relativePath).isFile) { "Template file not found: $relativePath" }
    }

    private fun safeFile(root: File, relativePath: String): File {
        require(relativePath.isNotBlank() && !File(relativePath).isAbsolute) { "Invalid template path" }
        val file = File(root, relativePath).canonicalFile
        require(file.path.startsWith(root.canonicalFile.path + File.separator)) { "Unsafe template path" }
        return file
    }

    private fun org.json.JSONArray.objects(): List<JSONObject> =
        (0 until length()).map { getJSONObject(it) }
}

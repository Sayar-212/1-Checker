package com.leakinspector.analysis.memory

import com.leakinspector.analysis.BaseDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

class StaticContextDetector(config: GuardianConfig, layerResolver: LayerResolver)
    : BaseDetector(config, layerResolver) {

    // Types that must never be held statically
    private val leakTypes = setOf(
        "Context", "Activity", "Fragment", "FragmentActivity",
        "AppCompatActivity", "View", "TextView", "RecyclerView",
        "ImageView", "Button", "EditText"
    )

    private val typePattern = leakTypes.joinToString("|")

    // Matches: var/val/lateinit var <name>: <LeakType>
    private val fieldPattern = Regex(
        """(?:var|val|lateinit\s+var)\s+\w+\s*:\s*($typePattern)\b"""
    )

    override fun analyze(file: StagedFile): List<Issue> {
        val lines = file.content.lines()
        val issues = mutableListOf<Issue>()

        var inCompanion = false
        var inObject = false
        var depth = 0

        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()

            // Track companion object / top-level object scope
            when {
                line.matches(Regex("""companion\s+object.*""")) -> { inCompanion = true; depth = 0 }
                line.matches(Regex("""^object\s+\w+.*""")) -> { inObject = true; depth = 0 }
            }

            if (inCompanion || inObject) {
                depth += line.count { it == '{' } - line.count { it == '}' }
                if (depth <= 0) { inCompanion = false; inObject = false }
            }

            if ((inCompanion || inObject) && fieldPattern.containsMatchIn(line)) {
                val typeName = fieldPattern.find(line)?.groupValues?.get(1) ?: "Context"
                issue(
                    file, i, Severity.ERROR, "LEAK_STATIC_CONTEXT",
                    "Static reference to $typeName will prevent garbage collection of this component.",
                    "Use WeakReference<$typeName> or restructure to avoid static component references.",
                    lines
                )?.let { issues += it }
            }
        }

        return issues
    }
}

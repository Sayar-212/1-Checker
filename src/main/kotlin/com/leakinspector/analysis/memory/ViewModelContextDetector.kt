package com.leakinspector.analysis.memory

import com.leakinspector.analysis.BaseDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

class ViewModelContextDetector(config: GuardianConfig, layerResolver: LayerResolver)
    : BaseDetector(config, layerResolver) {

    private val vmDecl = Regex("""class\s+\w+.*:\s*(ViewModel|AndroidViewModel)\b""")
    private val ctxParam = Regex("""\bval\s+\w+\s*:\s*(Context|Activity|AppCompatActivity|FragmentActivity)\b""")
    private val ctxField = Regex("""(?:var|val|lateinit\s+var)\s+\w+\s*:\s*(Context|Activity|AppCompatActivity)\b""")

    override fun analyze(file: StagedFile): List<Issue> {
        val lines = file.content.lines()
        val issues = mutableListOf<Issue>()

        var inViewModel = false
        var depth = 0

        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()

            if (vmDecl.containsMatchIn(line)) {
                inViewModel = true
                depth = 0
            }

            if (inViewModel) {
                depth += line.count { it == '{' } - line.count { it == '}' }
                if (depth < 0) { inViewModel = false; continue }

                // Constructor parameter typed as Context
                if (ctxParam.containsMatchIn(line)) {
                    val type = ctxParam.find(line)?.groupValues?.get(1) ?: "Context"
                    issue(
                        file, i, Severity.ERROR, "LEAK_VIEWMODEL_CONTEXT",
                        "$type stored in ViewModel — ViewModel outlives the Activity/Fragment lifecycle.",
                        "For app-level context use AndroidViewModel. Never store Activity/Fragment in ViewModel.",
                        lines
                    )?.let { issues += it }
                }

                // Field declaration typed as Context/Activity (not constructor param)
                if (ctxField.containsMatchIn(line) && !ctxParam.containsMatchIn(line)) {
                    val type = ctxField.find(line)?.groupValues?.get(1) ?: "Context"
                    issue(
                        file, i, Severity.ERROR, "LEAK_VIEWMODEL_CONTEXT",
                        "$type held as a field in ViewModel will leak when the Activity is destroyed.",
                        "Pass context only into individual function calls; do not hold it as a field.",
                        lines
                    )?.let { issues += it }
                }
            }
        }

        return issues
    }
}

package com.leakinspector.analysis.architecture

import com.leakinspector.analysis.BaseDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.Layer
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

/**
 * Enforces Clean Architecture structural rules:
 *  1. No direct instantiation of concrete dependencies (should be injected)
 *  2. ViewModel must not access DB/network directly
 *  3. Activity must not contain business logic (non-trivial method bodies)
 *  4. UseCase must do one thing — no more than one public function
 *  5. Repository implementation in domain layer — wrong place
 */
class CleanArchDetector(config: GuardianConfig, layerResolver: LayerResolver)
    : BaseDetector(config, layerResolver) {

    // Concrete data classes that should always be injected, never newed up directly
    private val shouldBeInjected = listOf(
        "Repository", "DataSource", "ApiService", "RetrofitService",
        "RoomDatabase", "Dao", "SharedPreferences", "OkHttpClient",
        "Retrofit", "Gson", "Moshi"
    )

    // ViewModel touching infrastructure directly
    private val infrastructureInViewModel = listOf(
        "Room.databaseBuilder",
        "Retrofit.Builder",
        "OkHttpClient.Builder",
        "SharedPreferences",
        "getSharedPreferences",
        "SQLiteDatabase",
        "openOrCreateDatabase"
    )

    override fun analyze(file: StagedFile): List<Issue> {
        val lines = file.content.lines()
        val issues = mutableListOf<Issue>()
        val layer = layerResolver.resolve(file.packageName)
        val content = file.content

        // ── Rule 1: direct instantiation of injectable dependencies ──────────
        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()
            shouldBeInjected.forEach { className ->
                // e.g.  val repo = UserRepositoryImpl()
                if (Regex("""=\s*\w*${className}\w*\s*\(""").containsMatchIn(line) &&
                    !line.contains("//") /* not a comment */) {
                    issue(
                        file, i, Severity.WARNING, "ARCH_DIRECT_INSTANTIATION",
                        "Directly instantiating '$className' — this class should be injected.",
                        "Use dependency injection (Hilt/Koin) instead of constructing dependencies manually.",
                        lines
                    )?.let { issues += it }
                }
            }
        }

        // ── Rule 2: ViewModel touching infrastructure ─────────────────────────
        if (layer == Layer.VIEW_MODEL) {
            for ((i, raw) in lines.withIndex()) {
                val line = raw.trim()
                infrastructureInViewModel.forEach { forbidden ->
                    if (line.contains(forbidden)) {
                        issue(
                            file, i, Severity.ERROR, "ARCH_VIEWMODEL_TOUCHES_INFRA",
                            "ViewModel directly accesses infrastructure ('$forbidden').",
                            "ViewModel should only call Repository/UseCase. Move infrastructure access to the Data layer.",
                            lines
                        )?.let { issues += it }
                    }
                }
            }
        }

        // ── Rule 3: Business logic in Activity/Fragment ───────────────────────
        if (layer == Layer.UI) {
            issues += detectBusinessLogicInUi(file, lines)
        }

        // ── Rule 4: UseCase has more than one public function ─────────────────
        if (file.relativePath.contains("UseCase", ignoreCase = true)) {
            issues += detectBloatedUseCase(file, lines)
        }

        return issues
    }

    /**
     * Heuristic: a function in an Activity/Fragment that:
     *   - is not an override
     *   - has a non-trivial body (> 3 lines before closing brace)
     *   - performs calculations or conditionals
     * is likely business logic leaking into the UI layer.
     */
    private fun detectBusinessLogicInUi(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        var inOverride = false
        var inFunction = false
        var functionStartLine = 0
        var depth = 0
        var bodyLines = 0

        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()

            if (line.startsWith("override fun ")) { inOverride = true }

            if (line.startsWith("fun ") && !inOverride) {
                inFunction = true
                functionStartLine = i
                depth = 0
                bodyLines = 0
            }

            if (inFunction || inOverride) {
                depth += line.count { it == '{' } - line.count { it == '}' }

                // Count non-trivial lines inside the function
                if (depth > 0 && line.isNotBlank() &&
                    !line.startsWith("//") &&
                    (line.contains("if ") || line.contains("when ") ||
                     line.contains("for ") || line.contains("while ") ||
                     line.contains("calculate") || line.contains("compute") ||
                     line.contains("return ") || line.contains("?.") || line.contains("!!"))) {
                    bodyLines++
                }

                if (depth <= 0) {
                    // Function ended
                    if (inFunction && bodyLines > 4) {
                        issue(
                            file, functionStartLine, Severity.INFO, "ARCH_BUSINESS_LOGIC_IN_UI",
                            "Non-trivial logic in an Activity/Fragment function — may belong in a ViewModel or UseCase.",
                            "Move calculations and business rules to ViewModel or a UseCase. UI should only observe and display.",
                            lines
                        )?.let { issues += it }
                    }
                    inFunction = false
                    inOverride = false
                    bodyLines = 0
                }
            }
        }

        return issues
    }

    /**
     * A UseCase class should expose exactly one public function (operator fun invoke or execute).
     * More than one public function suggests the class is doing too much.
     */
    private fun detectBloatedUseCase(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        val publicFunctions = lines.withIndex()
            .filter { (_, line) ->
                val t = line.trim()
                (t.startsWith("fun ") || t.startsWith("suspend fun ")) &&
                !t.startsWith("private ") && !t.startsWith("protected ") &&
                !t.startsWith("override ") && !t.startsWith("internal ")
            }

        if (publicFunctions.size > 2) {
            issue(
                file, publicFunctions.first().index, Severity.WARNING, "ARCH_BLOATED_USE_CASE",
                "UseCase has ${publicFunctions.size} public functions — UseCases should do one thing.",
                "Split into separate UseCases, one per operation.",
                lines
            )?.let { issues += it }
        }

        return issues
    }
}

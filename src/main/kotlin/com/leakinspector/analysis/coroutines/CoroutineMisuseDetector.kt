package com.leakinspector.analysis.coroutines

import com.leakinspector.analysis.BaseDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

class CoroutineMisuseDetector(config: GuardianConfig, layerResolver: LayerResolver)
    : BaseDetector(config, layerResolver) {

    private val lifecycleComponents = listOf(
        ": AppCompatActivity", ": Activity", ": Fragment",
        ": DialogFragment", ": BottomSheetDialogFragment"
    )

    override fun analyze(file: StagedFile): List<Issue> {
        val lines = file.content.lines()
        val issues = mutableListOf<Issue>()
        val content = file.content

        val isLifecycleFile = lifecycleComponents.any { content.contains(it) }
        val isViewModelFile = content.contains(": ViewModel") || content.contains(": AndroidViewModel")

        issues += detectGlobalScope(file, lines, isLifecycleFile, isViewModelFile)
        issues += detectRunBlocking(file, lines, isLifecycleFile)
        issues += detectLaunchWithoutErrorHandling(file, lines)
        issues += detectMainDispatcherInViewModel(file, lines, isViewModelFile)
        issues += detectSuspendOnMain(file, lines)

        return issues
    }

    // ── GlobalScope in lifecycle component or ViewModel ───────────────────────
    private fun detectGlobalScope(
        file: StagedFile, lines: List<String>,
        isLifecycle: Boolean, isViewModel: Boolean
    ): List<Issue> {
        if (!isLifecycle && !isViewModel) return emptyList()
        val issues = mutableListOf<Issue>()
        for ((i, raw) in lines.withIndex()) {
            if (raw.contains("GlobalScope.launch") || raw.contains("GlobalScope.async")) {
                val scope = if (isViewModel) "viewModelScope" else "lifecycleScope"
                issue(
                    file, i, Severity.ERROR, "COR_GLOBAL_SCOPE",
                    "GlobalScope coroutine is not tied to any lifecycle — will leak after destroy.",
                    "Replace with $scope.launch { } which is automatically cancelled.",
                    lines
                )?.let { issues += it }
            }
        }
        return issues
    }

    // ── runBlocking on main thread ────────────────────────────────────────────
    private fun detectRunBlocking(
        file: StagedFile, lines: List<String>, isLifecycle: Boolean
    ): List<Issue> {
        if (!isLifecycle) return emptyList()
        val issues = mutableListOf<Issue>()
        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()
            if (line.contains("runBlocking") && !line.startsWith("//")) {
                issue(
                    file, i, Severity.ERROR, "COR_RUN_BLOCKING",
                    "runBlocking on the main thread blocks the UI and can cause ANR.",
                    "Use lifecycleScope.launch { } and suspend functions instead of runBlocking.",
                    lines
                )?.let { issues += it }
            }
        }
        return issues
    }

    // ── launch {} without try/catch or CoroutineExceptionHandler ─────────────
    private fun detectLaunchWithoutErrorHandling(
        file: StagedFile, lines: List<String>
    ): List<Issue> {
        val issues = mutableListOf<Issue>()
        var inLaunch = false
        var depth = 0
        var launchLine = 0
        var hasTryCatch = false

        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()

            if (!inLaunch && (line.contains(".launch {") || line.contains(".launch{"))) {
                inLaunch = true
                launchLine = i
                depth = 0
                hasTryCatch = false
            }

            if (inLaunch) {
                depth += line.count { it == '{' } - line.count { it == '}' }
                if (line.contains("try {") || line.contains("try{")) hasTryCatch = true
                if (line.contains("CoroutineExceptionHandler")) hasTryCatch = true

                if (depth <= 0) {
                    if (!hasTryCatch) {
                        issue(
                            file, launchLine, Severity.WARNING, "COR_UNHANDLED_EXCEPTION",
                            "Coroutine launch block has no exception handling — exceptions will be silently lost.",
                            "Wrap the body in try/catch or pass a CoroutineExceptionHandler to the launch context.",
                            lines
                        )?.let { issues += it }
                    }
                    inLaunch = false
                }
            }
        }

        return issues
    }

    // ── withContext(Dispatchers.Main) inside ViewModel ────────────────────────
    private fun detectMainDispatcherInViewModel(
        file: StagedFile, lines: List<String>, isViewModel: Boolean
    ): List<Issue> {
        if (!isViewModel) return emptyList()
        val issues = mutableListOf<Issue>()
        for ((i, raw) in lines.withIndex()) {
            if (raw.contains("Dispatchers.Main") && !raw.trim().startsWith("//")) {
                issue(
                    file, i, Severity.WARNING, "COR_MAIN_DISPATCHER_IN_VM",
                    "ViewModel uses Dispatchers.Main — ViewModels should not drive UI thread dispatching.",
                    "Emit state via StateFlow/LiveData and let the UI observe it. The UI layer handles main-thread updates.",
                    lines
                )?.let { issues += it }
            }
        }
        return issues
    }

    // ── Suspend function that calls delay/IO without Dispatchers.IO ──────────
    private fun detectSuspendOnMain(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        var inSuspend = false
        var depth = 0
        var suspendLine = 0
        var hasDispatcher = false

        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()

            if (!inSuspend && line.matches(Regex("""suspend\s+fun\s+\w+.*"""))) {
                inSuspend = true
                suspendLine = i
                depth = 0
                hasDispatcher = false
            }

            if (inSuspend) {
                depth += line.count { it == '{' } - line.count { it == '}' }
                if (line.contains("withContext") || line.contains("Dispatchers.IO") ||
                    line.contains("Dispatchers.Default")) hasDispatcher = true

                // Network/disk call without explicit dispatcher
                val hasBlockingOp = line.contains("executeBlocking") ||
                        line.contains("blockingGet") ||
                        line.contains(".execute()") // OkHttp sync call
                if (hasBlockingOp && !hasDispatcher) {
                    issue(
                        file, i, Severity.WARNING, "COR_BLOCKING_IN_SUSPEND",
                        "Blocking operation inside suspend function without withContext(Dispatchers.IO).",
                        "Wrap blocking calls: withContext(Dispatchers.IO) { blockingOperation() }",
                        lines
                    )?.let { issues += it }
                }

                if (depth <= 0) inSuspend = false
            }
        }

        return issues
    }
}

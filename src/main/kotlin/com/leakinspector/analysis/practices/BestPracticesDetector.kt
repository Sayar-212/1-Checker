package com.leakinspector.analysis.practices

import com.leakinspector.analysis.BaseDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

class BestPracticesDetector(config: GuardianConfig, layerResolver: LayerResolver)
    : BaseDetector(config, layerResolver) {

    override fun analyze(file: StagedFile): List<Issue> {
        val lines = file.content.lines()
        val issues = mutableListOf<Issue>()

        issues += detectExposedMutableState(file, lines)
        issues += detectBroadExceptionCatch(file, lines)
        issues += detectEmptyCatch(file, lines)
        issues += detectHardcodedStrings(file, lines)
        issues += detectLogInProduction(file, lines)
        issues += detectTodoWithoutTicket(file, lines)
        issues += detectForceUnwrap(file, lines)

        return issues
    }

    // ── Mutable backing state exposed publicly ────────────────────────────────
    // Pattern: public _xxx = MutableStateFlow / MutableLiveData
    private fun detectExposedMutableState(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        val pattern = Regex("""^\s*(?:val|var)\s+(_\w+)\s*=\s*Mutable(StateFlow|LiveData|State)\b""")
        for ((i, raw) in lines.withIndex()) {
            val match = pattern.find(raw) ?: continue
            // Check if it's not private
            if (!raw.contains("private")) {
                issue(
                    file, i, Severity.WARNING, "BP_EXPOSED_MUTABLE_STATE",
                    "Mutable backing field '${match.groupValues[1]}' is not private.",
                    "Mark it private: `private val ${match.groupValues[1]} = Mutable${match.groupValues[2]}(...)` and expose only the immutable version.",
                    lines
                )?.let { issues += it }
            }
        }
        return issues
    }

    // ── catch (e: Exception) or catch (e: Throwable) ──────────────────────────
    private fun detectBroadExceptionCatch(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        val pattern = Regex("""catch\s*\(\s*\w+\s*:\s*(Exception|Throwable)\s*\)""")
        for ((i, raw) in lines.withIndex()) {
            if (pattern.containsMatchIn(raw)) {
                issue(
                    file, i, Severity.WARNING, "BP_BROAD_EXCEPTION",
                    "Catching generic ${pattern.find(raw)?.groupValues?.get(1)} hides unexpected errors.",
                    "Catch the specific exception type(s) you expect. Use a top-level CoroutineExceptionHandler for coroutines.",
                    lines
                )?.let { issues += it }
            }
        }
        return issues
    }

    // ── Empty catch block ─────────────────────────────────────────────────────
    private fun detectEmptyCatch(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()
            // } catch (...) { }  or  } catch (...) {\n}
            if (Regex("""catch\s*\(.*\)\s*\{\s*\}""").containsMatchIn(line)) {
                issue(
                    file, i, Severity.WARNING, "BP_EMPTY_CATCH",
                    "Empty catch block silently swallows the exception.",
                    "At minimum log the error. Better: propagate it or surface it as a UI state.",
                    lines
                )?.let { issues += it }
            }
            // catch block immediately followed by a closing brace on the next line
            if (line.matches(Regex("""catch\s*\(.*\)\s*\{"""))) {
                val next = lines.getOrElse(i + 1) { "" }.trim()
                if (next == "}" || next == "} ") {
                    issue(
                        file, i, Severity.WARNING, "BP_EMPTY_CATCH",
                        "Empty catch block silently swallows the exception.",
                        "At minimum log the error. Better: propagate it or surface it as a UI state.",
                        lines
                    )?.let { issues += it }
                }
            }
        }
        return issues
    }

    // ── Hardcoded user-visible strings ────────────────────────────────────────
    private fun detectHardcodedStrings(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        // Only check UI files (Activity / Fragment / Composable)
        val isUiFile = file.content.contains(": AppCompatActivity") ||
                       file.content.contains(": Fragment") ||
                       file.content.contains("@Composable")
        if (!isUiFile) return emptyList()

        val pattern = Regex("""setText\s*\(\s*"([^"]{4,})"\s*\)|text\s*=\s*"([^"]{4,})"""")
        for ((i, raw) in lines.withIndex()) {
            if (pattern.containsMatchIn(raw) && !raw.trim().startsWith("//")) {
                issue(
                    file, i, Severity.INFO, "BP_HARDCODED_STRING",
                    "Hardcoded string literal in UI — won't support localisation.",
                    "Move to res/values/strings.xml and reference with R.string.xxx or stringResource().",
                    lines
                )?.let { issues += it }
            }
        }
        return issues
    }

    // ── Log.d/v/i calls that should not reach production ─────────────────────
    private fun detectLogInProduction(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        val pattern = Regex("""\bLog\.(d|v|i|w|e)\s*\(""")
        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()
            if (pattern.containsMatchIn(line) && !line.startsWith("//")) {
                issue(
                    file, i, Severity.INFO, "BP_LOG_IN_CODE",
                    "Raw Log call found — these should be wrapped or removed before release.",
                    "Use a logging abstraction (Timber, or a debug-only wrapper) so logs are stripped in release builds.",
                    lines
                )?.let { issues += it }
            }
        }
        return issues
    }

    // ── TODO / FIXME without a ticket reference ───────────────────────────────
    private fun detectTodoWithoutTicket(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        val pattern = Regex("""//\s*(TODO|FIXME|HACK|XXX)\b(?!.*#\d)""", RegexOption.IGNORE_CASE)
        for ((i, raw) in lines.withIndex()) {
            if (pattern.containsMatchIn(raw)) {
                issue(
                    file, i, Severity.INFO, "BP_TODO_NO_TICKET",
                    "TODO/FIXME without a ticket reference — risks being forgotten.",
                    "Add a ticket number: // TODO #1234 — description",
                    lines
                )?.let { issues += it }
            }
        }
        return issues
    }

    // ── Force-unwrap (!!) ─────────────────────────────────────────────────────
    private fun detectForceUnwrap(file: StagedFile, lines: List<String>): List<Issue> {
        val issues = mutableListOf<Issue>()
        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()
            // Count !! occurrences, skip comments and string literals (basic heuristic)
            if (!line.startsWith("//") && line.contains("!!") &&
                !line.contains("\".*!!.*\"".toRegex())) {
                val count = line.split("!!").size - 1
                if (count > 0) {
                    issue(
                        file, i, Severity.WARNING, "BP_FORCE_UNWRAP",
                        "Force non-null assertion (!!) will crash if the value is null.",
                        "Use safe calls (?.), elvis operator (?:), or require()/checkNotNull() with a clear message.",
                        lines
                    )?.let { issues += it }
                }
            }
        }
        return issues
    }
}

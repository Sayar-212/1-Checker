package com.leakinspector.analysis.memory

import com.leakinspector.analysis.BaseDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

class ListenerLeakDetector(config: GuardianConfig, layerResolver: LayerResolver)
    : BaseDetector(config, layerResolver) {

    private val registerPattern = Regex(
        """\b(registerListener|addListener|addObserver|addCallback|register\w+|setOn\w+Listener)\s*\("""
    )
    private val unregisterPattern = Regex(
        """\b(unregisterListener|removeListener|removeObserver|removeCallback|unregister\w+)\s*\("""
    )

    override fun analyze(file: StagedFile): List<Issue> {
        val lines = file.content.lines()
        val issues = mutableListOf<Issue>()
        val content = file.content

        val registrations = registerPattern.findAll(content).toList()
        if (registrations.isEmpty()) return emptyList()

        val hasUnregister = unregisterPattern.containsMatchIn(content)
        if (hasUnregister) return emptyList()   // assume it's handled

        for (match in registrations) {
            val lineIndex = content.substring(0, match.range.first).count { it == '\n' }
            issue(
                file, lineIndex, Severity.WARNING, "LEAK_UNREGISTERED_LISTENER",
                "\"${match.groupValues[1]}\" called but no matching unregister/remove found in this file.",
                "Call the matching unregister in onStop() or onDestroyView() to avoid listener leaks.",
                lines
            )?.let { issues += it }
        }

        return issues
    }
}

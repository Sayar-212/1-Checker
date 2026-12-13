package com.leakinspector.analysis

import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

/**
 * All detectors extend this. Each detector gets:
 *  - the file content split into lines
 *  - the resolved architectural layer
 *  - helper functions to build issues and check if a rule is enabled
 */
abstract class BaseDetector(
    protected val config: GuardianConfig,
    protected val layerResolver: LayerResolver
) {
    abstract fun analyze(file: StagedFile): List<Issue>

    protected fun issue(
        file: StagedFile,
        lineIndex: Int,         // 0-based
        severity: Severity,
        rule: String,
        message: String,
        suggestion: String,
        lines: List<String>
    ): Issue? {
        if (!config.isRuleEnabled(rule)) return null
        return Issue(
            file = file.relativePath,
            line = lineIndex + 1,
            severity = severity,
            category = categoryForRule(rule),
            rule = rule,
            message = message,
            suggestion = suggestion,
            snippet = lines.getOrElse(lineIndex) { "" }.trim()
        )
    }

    private fun categoryForRule(rule: String) = when {
        rule.startsWith("LEAK_")   -> com.leakinspector.model.Category.MEMORY_LEAK
        rule.startsWith("MVVM_")   -> com.leakinspector.model.Category.MVVM_VIOLATION
        rule.startsWith("ARCH_")   -> com.leakinspector.model.Category.CLEAN_ARCH
        rule.startsWith("COR_")    -> com.leakinspector.model.Category.COROUTINE_MISUSE
        else                       -> com.leakinspector.model.Category.BEST_PRACTICE
    }
}

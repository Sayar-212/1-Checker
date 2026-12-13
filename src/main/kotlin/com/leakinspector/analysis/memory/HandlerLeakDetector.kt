package com.leakinspector.analysis.memory

import com.leakinspector.analysis.BaseDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

class HandlerLeakDetector(config: GuardianConfig, layerResolver: LayerResolver)
    : BaseDetector(config, layerResolver) {

    override fun analyze(file: StagedFile): List<Issue> {
        val lines = file.content.lines()
        val issues = mutableListOf<Issue>()

        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()

            // inner class extending Handler
            if (Regex("""inner\s+class\s+\w+.*:\s*Handler\b""").containsMatchIn(line)) {
                issue(
                    file, i, Severity.ERROR, "LEAK_HANDLER_INNER_CLASS",
                    "Inner class extending Handler holds an implicit reference to the outer Activity/Fragment.",
                    "Make it a static (non-inner) class and use WeakReference to access the outer component.",
                    lines
                )?.let { issues += it }
            }

            // anonymous object : Handler
            if (Regex("""=\s*object\s*:\s*Handler\b""").containsMatchIn(line)) {
                issue(
                    file, i, Severity.WARNING, "LEAK_HANDLER_INNER_CLASS",
                    "Anonymous Handler captures the enclosing scope implicitly.",
                    "Extract to a named static class and hold a WeakReference to anything you need from the outer class.",
                    lines
                )?.let { issues += it }
            }

            // inner AsyncTask / Runnable / Thread
            if (Regex("""inner\s+class\s+\w+.*:\s*(AsyncTask|Runnable|Thread)\b""").containsMatchIn(line)) {
                val base = Regex(""":\s*(\w+)""").find(line)?.groupValues?.get(1) ?: "background class"
                issue(
                    file, i, Severity.ERROR, "LEAK_INNER_ASYNC",
                    "Inner $base holds an implicit reference to the outer class — prevents GC.",
                    "Use a static class + WeakReference, or replace AsyncTask with coroutines (lifecycleScope.launch).",
                    lines
                )?.let { issues += it }
            }
        }

        return issues
    }
}

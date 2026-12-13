package com.leakinspector.model

enum class Severity(val label: String, val emoji: String) {
    ERROR("Error", "🔴"),
    WARNING("Warning", "🟡"),
    INFO("Info", "🔵")
}

enum class Category(val displayName: String, val emoji: String) {
    MEMORY_LEAK("Memory Leaks", "🧠"),
    MVVM_VIOLATION("MVVM Violations", "🏗️"),
    CLEAN_ARCH("Clean Architecture", "📐"),
    BEST_PRACTICE("Best Practices", "✅"),
    COROUTINE_MISUSE("Coroutine Misuse", "⚡")
}

data class Issue(
    val file: String,           // relative path
    val line: Int,
    val severity: Severity,
    val category: Category,
    val rule: String,           // e.g. "VIEWMODEL_NO_CONTEXT"
    val message: String,
    val suggestion: String,
    val snippet: String = ""    // the offending line of code
)

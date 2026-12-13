package com.leakinspector.analysis.architecture

import com.leakinspector.analysis.BaseDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.Layer
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity

/**
 * Detects cross-layer import violations:
 *
 *  UI layer         → must not import ViewModel internals or Data layer directly
 *  ViewModel layer  → must not import UI classes (View, Activity, Fragment, Compose UI)
 *  Domain layer     → must not import Android framework or Data layer
 *  Data layer       → must not import ViewModel or UI
 */
class MvvmLayerBoundaryDetector(config: GuardianConfig, layerResolver: LayerResolver)
    : BaseDetector(config, layerResolver) {

    // Android UI / View framework imports — forbidden in ViewModel and Domain
    private val androidUiImports = listOf(
        "android.widget.",
        "android.view.",
        "androidx.recyclerview.",
        "androidx.appcompat.",
        "androidx.fragment.app.",
        "androidx.compose.ui.",
        "androidx.compose.material",
        "androidx.compose.runtime.",
        "android.app.Activity",
        "android.app.Fragment"
    )

    // Android framework imports — forbidden in Domain layer
    private val androidFrameworkImports = listOf(
        "android.content.Context",
        "android.content.Intent",
        "android.os.",
        "android.app.",
        "android.util.Log"
    )

    // Data layer class name patterns — UI should not import these directly
    private val dataLayerPatterns = listOf(
        "Repository", "DataSource", "Dao", "ApiService",
        "RetrofitService", "RoomDatabase", "SharedPreferences"
    )

    override fun analyze(file: StagedFile): List<Issue> {
        val lines = file.content.lines()
        val issues = mutableListOf<Issue>()
        val layer = layerResolver.resolve(file.packageName)

        for ((i, raw) in lines.withIndex()) {
            val line = raw.trim()
            if (!line.startsWith("import ")) continue

            val imported = line.removePrefix("import ").trim()

            when (layer) {
                Layer.VIEW_MODEL -> {
                    // ViewModel must not touch any Android View/UI class
                    androidUiImports.forEach { forbidden ->
                        if (imported.startsWith(forbidden)) {
                            issue(
                                file, i, Severity.ERROR, "MVVM_VIEWMODEL_IMPORTS_UI",
                                "ViewModel imports UI class '$imported' — breaks MVVM separation.",
                                "Move UI-related logic to the Activity/Fragment. ViewModel should only expose state.",
                                lines
                            )?.let { issues += it }
                        }
                    }
                }

                Layer.DOMAIN -> {
                    // Domain must be pure Kotlin — no Android framework
                    androidFrameworkImports.forEach { forbidden ->
                        if (imported.startsWith(forbidden)) {
                            issue(
                                file, i, Severity.ERROR, "MVVM_DOMAIN_IMPORTS_ANDROID",
                                "Domain layer imports Android framework class '$imported'.",
                                "Domain layer must be pure Kotlin/Java. Use abstractions/interfaces instead.",
                                lines
                            )?.let { issues += it }
                        }
                    }
                    androidUiImports.forEach { forbidden ->
                        if (imported.startsWith(forbidden)) {
                            issue(
                                file, i, Severity.ERROR, "MVVM_DOMAIN_IMPORTS_UI",
                                "Domain layer imports UI class '$imported' — domain must be framework-free.",
                                "Remove all Android/UI imports from domain. Define interfaces that the data layer implements.",
                                lines
                            )?.let { issues += it }
                        }
                    }
                }

                Layer.UI -> {
                    // UI should not directly import Repository / DAO / DataSource
                    dataLayerPatterns.forEach { pattern ->
                        if (imported.contains(pattern, ignoreCase = true)) {
                            issue(
                                file, i, Severity.WARNING, "MVVM_UI_IMPORTS_DATA",
                                "UI layer directly imports data-layer class '$imported'.",
                                "Access data only through a ViewModel. Never import Repository/DAO in UI.",
                                lines
                            )?.let { issues += it }
                        }
                    }
                }

                else -> { /* DATA and UNKNOWN — no cross-boundary rules applied yet */ }
            }
        }

        return issues
    }
}

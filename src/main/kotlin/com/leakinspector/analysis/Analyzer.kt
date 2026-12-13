package com.leakinspector.analysis

import com.intellij.openapi.project.Project
import com.leakinspector.analysis.architecture.CleanArchDetector
import com.leakinspector.analysis.architecture.MvvmLayerBoundaryDetector
import com.leakinspector.analysis.coroutines.CoroutineMisuseDetector
import com.leakinspector.analysis.memory.HandlerLeakDetector
import com.leakinspector.analysis.memory.ListenerLeakDetector
import com.leakinspector.analysis.memory.StaticContextDetector
import com.leakinspector.analysis.memory.ViewModelContextDetector
import com.leakinspector.analysis.practices.BestPracticesDetector
import com.leakinspector.config.GuardianConfig
import com.leakinspector.config.LayerResolver
import com.leakinspector.git.StagedFile
import com.leakinspector.git.StagedFilesProvider
import com.leakinspector.model.Category
import com.leakinspector.model.Issue

data class AnalysisResult(
    val issues: List<Issue>,
    val filesScanned: Int,
    val configFound: Boolean
) {
    val byCategory: Map<Category, List<Issue>>
        get() = issues.groupBy { it.category }
            .toSortedMap(compareBy { it.ordinal })

    val errorCount get() = issues.count { it.severity == com.leakinspector.model.Severity.ERROR }
    val warningCount get() = issues.count { it.severity == com.leakinspector.model.Severity.WARNING }
    val infoCount get() = issues.count { it.severity == com.leakinspector.model.Severity.INFO }
}

object Analyzer {

    fun run(project: Project): AnalysisResult {
        val config = GuardianConfig.load(project)
        val configFound = project.basePath?.let {
            java.io.File("$it/.codeguardian/config.json").exists()
        } ?: false

        val layerResolver = LayerResolver(config)

        val detectors = listOf(
            StaticContextDetector(config, layerResolver),
            ViewModelContextDetector(config, layerResolver),
            HandlerLeakDetector(config, layerResolver),
            ListenerLeakDetector(config, layerResolver),
            MvvmLayerBoundaryDetector(config, layerResolver),
            CleanArchDetector(config, layerResolver),
            BestPracticesDetector(config, layerResolver),
            CoroutineMisuseDetector(config, layerResolver)
        )

        val stagedFiles: List<StagedFile> = StagedFilesProvider.get(project)

        val issues = stagedFiles
            .flatMap { file -> detectors.flatMap { it.analyze(file) } }
            .sortedWith(
                compareBy({ it.severity.ordinal }, { it.category.ordinal }, { it.file }, { it.line })
            )

        return AnalysisResult(
            issues = issues,
            filesScanned = stagedFiles.size,
            configFound = configFound
        )
    }
}

package com.leakinspector.git

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import git4idea.repo.GitRepositoryManager
import java.io.File

data class StagedFile(
    val relativePath: String,
    val absolutePath: String,
    val content: String,
    val packageName: String   // extracted from the file itself
)

object StagedFilesProvider {

    fun get(project: Project): List<StagedFile> {
        val repoManager = GitRepositoryManager.getInstance(project)
        val repos = repoManager.repositories
        if (repos.isEmpty()) return emptyList()

        val results = mutableListOf<StagedFile>()

        for (repo in repos) {
            val repoRoot = repo.root.path

            val process = ProcessBuilder("git", "diff", "--cached", "--name-only")
                .directory(File(repoRoot))
                .redirectErrorStream(true)
                .start()

            val output = process.inputStream.bufferedReader().readText().trim()
            process.waitFor()

            if (output.isBlank()) continue

            output.lines()
                .filter { it.endsWith(".kt") || it.endsWith(".java") }
                .forEach { relativePath ->
                    val absolutePath = "$repoRoot/$relativePath"
                    val vFile = LocalFileSystem.getInstance()
                        .findFileByPath(absolutePath) ?: return@forEach
                    if (!vFile.exists()) return@forEach

                    val content = vFile.contentsToByteArray().toString(Charsets.UTF_8)
                    val pkg = extractPackage(content)

                    results.add(StagedFile(relativePath, absolutePath, content, pkg))
                }
        }

        return results
    }

    private fun extractPackage(content: String): String {
        val line = content.lines().firstOrNull { it.trimStart().startsWith("package ") } ?: return ""
        return line.trim().removePrefix("package ").trim()
    }
}

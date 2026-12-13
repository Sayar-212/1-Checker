package com.leakinspector.config

import com.intellij.openapi.project.Project
import org.json.JSONObject
import java.io.File

/**
 * Reads .codeguardian/config.json from the project root.
 * Falls back to conventional defaults if the file doesn't exist.
 *
 * Example config.json:
 * {
 *   "layers": {
 *     "ui":        ["com.myapp.ui", "com.myapp.presentation"],
 *     "viewmodel": ["com.myapp.viewmodel"],
 *     "domain":    ["com.myapp.domain", "com.myapp.usecase"],
 *     "data":      ["com.myapp.data", "com.myapp.repository"]
 *   },
 *   "rules": {
 *     "disabled": ["HARDCODED_STRING"]
 *   }
 * }
 */
data class GuardianConfig(
    val uiPackages: List<String>,
    val viewModelPackages: List<String>,
    val domainPackages: List<String>,
    val dataPackages: List<String>,
    val disabledRules: Set<String>
) {
    fun isRuleEnabled(rule: String) = rule !in disabledRules

    companion object {
        private val DEFAULT = GuardianConfig(
            uiPackages = listOf(".ui.", ".presentation.", ".screen.", ".view."),
            viewModelPackages = listOf(".viewmodel.", ".vm."),
            domainPackages = listOf(".domain.", ".usecase.", ".interactor."),
            dataPackages = listOf(".data.", ".repository.", ".datasource.", ".remote.", ".local."),
            disabledRules = emptySet()
        )

        fun load(project: Project): GuardianConfig {
            val configFile = File("${project.basePath}/.codeguardian/config.json")
            if (!configFile.exists()) return DEFAULT

            return try {
                val json = JSONObject(configFile.readText())
                val layers = json.optJSONObject("layers")
                val rulesObj = json.optJSONObject("rules")

                GuardianConfig(
                    uiPackages = layers?.parseList("ui") ?: DEFAULT.uiPackages,
                    viewModelPackages = layers?.parseList("viewmodel") ?: DEFAULT.viewModelPackages,
                    domainPackages = layers?.parseList("domain") ?: DEFAULT.domainPackages,
                    dataPackages = layers?.parseList("data") ?: DEFAULT.dataPackages,
                    disabledRules = rulesObj?.parseList("disabled")?.toSet() ?: emptySet()
                )
            } catch (e: Exception) {
                DEFAULT
            }
        }

        private fun JSONObject.parseList(key: String): List<String>? {
            val arr = optJSONArray(key) ?: return null
            return (0 until arr.length()).map { arr.getString(it) }
        }
    }
}

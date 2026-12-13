package com.leakinspector.config

enum class Layer { UI, VIEW_MODEL, DOMAIN, DATA, UNKNOWN }

class LayerResolver(private val config: GuardianConfig) {

    fun resolve(packageName: String): Layer {
        val pkg = ".$packageName."
        return when {
            config.uiPackages.any { pkg.contains(it) }          -> Layer.UI
            config.viewModelPackages.any { pkg.contains(it) }   -> Layer.VIEW_MODEL
            config.domainPackages.any { pkg.contains(it) }      -> Layer.DOMAIN
            config.dataPackages.any { pkg.contains(it) }        -> Layer.DATA
            // class-name heuristics if package name alone is insufficient
            packageName.contains("ViewModel", ignoreCase = true) -> Layer.VIEW_MODEL
            packageName.contains("Activity", ignoreCase = true)  -> Layer.UI
            packageName.contains("Fragment", ignoreCase = true)  -> Layer.UI
            packageName.contains("UseCase", ignoreCase = true)   -> Layer.DOMAIN
            packageName.contains("Repository", ignoreCase = true)-> Layer.DATA
            else -> Layer.UNKNOWN
        }
    }
}

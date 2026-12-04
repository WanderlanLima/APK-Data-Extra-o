package com.exemplo.backupjogos

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

data class AppInfoItem(
    val pacote: String,
    val nome: String,
    val isSistema: Boolean
)

fun listarApps(pm: PackageManager): List<AppInfoItem> =
    pm.getInstalledPackages(0)
        .mapNotNull { info ->
            val ai = info.applicationInfo ?: return@mapNotNull null
            AppInfoItem(
                pacote = info.packageName,
                nome = ai.loadLabel(pm).toString(),
                isSistema = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            )
        }
        .sortedBy { it.nome.lowercase() }

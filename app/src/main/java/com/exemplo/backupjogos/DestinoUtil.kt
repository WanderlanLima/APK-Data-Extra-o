package com.exemplo.backupjogos

import android.net.Uri
import android.provider.DocumentsContract

object DestinoUtil {

    /**
     * Converte a URI devolvida pelo seletor de pastas (Storage Access Framework)
     * em um caminho real, como /storage/emulated/0/Jogos.
     * O shell do Shizuku não consegue gravar em content:// URIs, então o caminho é necessário.
     * Funciona para o armazenamento interno e para cartões SD ("/storage/XXXX-XXXX/...").
     * Retorna null para pastas de outros provedores (ex.: Downloads), que o usuário pode digitar manualmente.
     */
    fun uriParaCaminho(uri: Uri): String? {
        if (uri.authority != "com.android.externalstorage.documents") return null

        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(uri)   // ex.: "primary:Jogos/Backup"
            val partes = docId.split(":", limit = 2)
            val volume = partes[0]
            val subcaminho = partes.getOrElse(1) { "" }.trimEnd('/')

            val base = if (volume.equals("primary", ignoreCase = true)) {
                "/storage/emulated/0"
            } else {
                "/storage/$volume"
            }
            if (subcaminho.isEmpty()) base else "$base/$subcaminho"
        }.getOrNull()
    }
}

package com.exemplo.backupjogos

/** Quais partes do app devem ser copiadas. */
data class Opcoes(
    val apk: Boolean = true,
    val dados: Boolean = true,     // /data/data/<pkg>: files/, shared_prefs/, databases/, cache/
    val externo: Boolean = true,   // /sdcard/Android/data/<pkg>: cache e dados externos
    val obb: Boolean = true        // /sdcard/Android/obb/<pkg>: arquivos grandes de jogos
)

object BackupService {

    /** Escapa um caminho para uso seguro dentro de "sh -c". */
    private fun q(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    private fun copiaSeExistir(origem: String, destino: String): String =
        "if [ -d ${q(origem)} ]; then mkdir -p ${q(destino)} && cp -r ${q(origem)}/. ${q(destino)}; fi"

    /**
     * Copia o app para [destinoBase]/<pacote>/ conforme [op].
     * Observação: cp -r é usado (e não -a) porque pastas no armazenamento
     * compartilhado (FUSE) não aceitam mudar o dono dos arquivos.
     */
    fun fazerBackup(pacote: String, destinoBase: String, op: Opcoes): String = runCatching {
        val raiz = destinoBase.trimEnd('/') + "/" + pacote
        val comandos = mutableListOf(
            "am force-stop $pacote",          // evita copiar com o app em uso
            "mkdir -p ${q(raiz)}"
        )

        if (op.apk) {
            val pastaApk = "$raiz/apk"
            comandos += "mkdir -p ${q(pastaApk)} && pm path $pacote | sed 's/^package://' | " +
                "while read p; do cp \"\$p\" ${q("$pastaApk/")}; done"
        }
        if (op.dados) comandos += copiaSeExistir("/data/data/$pacote", "$raiz/dados")
        if (op.externo) comandos += copiaSeExistir("/storage/emulated/0/Android/data/$pacote", "$raiz/externo")
        if (op.obb) comandos += copiaSeExistir("/storage/emulated/0/Android/obb/$pacote", "$raiz/obb")

        val erros = StringBuilder()
        for (cmd in comandos) {
            val (codigo, saida) = ShellRunner.executar(cmd)
            if (codigo != 0) {
                erros.append("  falhou: ${cmd.take(70)}\n${saida.trim()}\n")
            }
        }

        if (erros.isEmpty()) "✔ $pacote copiado para $raiz"
        else "⚠ $pacote concluído com erros:\n$erros"
    }.getOrElse { "✖ $pacote: ${it.message}" }
}

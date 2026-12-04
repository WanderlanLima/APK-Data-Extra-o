package com.exemplo.backupjogos

/** Quais partes do app devem ser copiadas. */
data class Opcoes(
    val apk: Boolean = true,
    val dados: Boolean = true,     // /data/data/<pkg> (inclui files/, shared_prefs/, databases/, cache/)
    val externo: Boolean = true,   // Android/data e Android/media no armazenamento
    val obb: Boolean = true        // Android/obb (arquivos grandes de conteúdo)
)

object BackupService {

    /** Escapa um caminho para uso seguro dentro de "sh -c". */
    private fun q(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    /** Copia um diretório se ele existir e for acessível; avisa caso contrário. */
    private fun copia(origem: String, destino: String, rotulo: String): String =
        "if [ -d ${q(origem)} ]; then " +
            "mkdir -p ${q(destino)} && cp -r ${q(origem)}/. ${q(destino)} && echo 'OK: $rotulo'; " +
        "else echo 'AVISO: $rotulo nao encontrado ou sem acesso ($origem)'; fi"

    /**
     * Copia todos os diretórios do app para [destinoBase]/<pacote>/ usando o modo de acesso [modo].
     * Observação: cp -r não preserva o dono dos arquivos, porque destinos em /sdcard
     * (FUSE) não permitem trocar o dono. Para restaurar, é preciso ajustar permissões depois.
     */
    fun fazerBackup(pacote: String, destinoBase: String, op: Opcoes, modo: Modo): String = runCatching {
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
        if (op.dados) {
            comandos += copia("/data/data/$pacote", "$raiz/dados", "dados internos")
            comandos += copia("/data/user_de/0/$pacote", "$raiz/dados_criptografados", "dados criptografados do aparelho")
        }
        if (op.externo) {
            comandos += copia("/storage/emulated/0/Android/data/$pacote", "$raiz/externo", "dados e cache externos")
            comandos += copia("/storage/emulated/0/Android/media/$pacote", "$raiz/midia", "midia")
        }
        if (op.obb) {
            comandos += copia("/storage/emulated/0/Android/obb/$pacote", "$raiz/obb", "OBB")
        }

        val erros = StringBuilder()
        val avisos = StringBuilder()
        for (cmd in comandos) {
            val (codigo, saida) = ShellRunner.executar(cmd, modo)
            if (codigo != 0) erros.append("  falhou: ${cmd.take(70)}\n${saida.trim()}\n")
            saida.lines().filter { it.startsWith("AVISO") }.forEach { avisos.append("  $it\n") }
        }

        if (erros.isEmpty() && avisos.isEmpty()) "✔ $pacote copiado para $raiz"
        else "⚠ $pacote concluído com problemas:\n$avisos$erros"
    }.getOrElse { "✖ $pacote: ${it.message}" }
}

package com.exemplo.backupjogos

import rikka.shizuku.Shizuku

/** Forma de acesso usada para executar os comandos de cópia. */
enum class Modo { ROOT, SHIZUKU, NENHUM }

/**
 * Executa comandos de shell com root (su) ou com privilégios do Shizuku (uid 2000).
 * Shizuku.newProcess é oculto na API pública, por isso usamos reflexão.
 */
object ShellRunner {

    private val metodoNewProcess by lazy {
        Shizuku::class.java
            .getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            .apply { isAccessible = true }
    }

    /** Verdadeiro se o aparelho concede root ao app (o su responde com uid 0). */
    fun temRoot(): Boolean = runCatching {
        val processo = Runtime.getRuntime().exec(arrayOf("su", "-c", "id -u"))
        val saida = processo.inputStream.bufferedReader().readText().trim()
        processo.waitFor() == 0 && saida == "0"
    }.getOrDefault(false)

    /** Root tem prioridade; o Shizuku é usado quando não há root. */
    fun modoDisponivel(shizukuOk: Boolean): Modo = when {
        temRoot() -> Modo.ROOT
        shizukuOk -> Modo.SHIZUKU
        else -> Modo.NENHUM
    }

    /** Retorna o código de saída e a saída combinada (stdout + stderr). */
    fun executar(comando: String, modo: Modo): Pair<Int, String> {
        val processo: Process = when (modo) {
            Modo.ROOT -> Runtime.getRuntime().exec(arrayOf("su", "-c", "($comando) 2>&1"))
            Modo.SHIZUKU -> metodoNewProcess.invoke(
                null, arrayOf("sh", "-c", "($comando) 2>&1"), null, null
            ) as Process
            Modo.NENHUM -> error("Nenhum acesso disponível (root ou Shizuku)")
        }
        val saida = processo.inputStream.bufferedReader().readText()
        return processo.waitFor() to saida
    }
}

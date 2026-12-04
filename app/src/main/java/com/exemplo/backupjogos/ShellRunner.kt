package com.exemplo.backupjogos

import rikka.shizuku.Shizuku

/**
 * Executa comandos de shell com privilégios do Shizuku (uid 2000, igual ao ADB).
 * Shizuku.newProcess é um método oculto na API pública, por isso usamos reflexão.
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

    /** Retorna o código de saída e a saída combinada (stdout + stderr). */
    fun executar(comando: String): Pair<Int, String> {
        // "2>&1" junta stderr no stdout, evitando travar o processo com buffer cheio.
        val processo = metodoNewProcess.invoke(
            null,
            arrayOf("sh", "-c", "($comando) 2>&1"),
            null,
            null
        ) as Process

        val saida = processo.inputStream.bufferedReader().readText()
        val codigo = processo.waitFor()
        return codigo to saida
    }
}

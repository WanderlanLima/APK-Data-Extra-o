package com.exemplo.backupjogos

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme { TelaPrincipal() }
        }
    }
}

fun shizukuPronto(): Boolean = runCatching {
    Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
}.getOrDefault(false)

@Composable
fun TelaPrincipal() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("config", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val apps = remember { listarApps(ctx.packageManager) }

    var shizuku by remember { mutableStateOf(shizukuPronto()) }
    var destino by remember {
        mutableStateOf(prefs.getString("destino", "/storage/emulated/0/BackupJogos") ?: "")
    }
    var opcoes by remember { mutableStateOf(Opcoes()) }
    var filtro by remember { mutableStateOf("") }
    var mostrarSistema by remember { mutableStateOf(false) }
    var selecionados by remember { mutableStateOf(setOf<String>()) }
    var progresso by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf("") }
    var rodando by remember { mutableStateOf(false) }
    val log = remember { mutableStateListOf<String>() }
    var modo by remember { mutableStateOf(Modo.NENHUM) }

    // Detecta root/Shizuku fora da thread principal (o 'su' pode demorar)
    LaunchedEffect(shizuku) {
        modo = withContext(Dispatchers.IO) { ShellRunner.modoDisponivel(shizuku) }
    }

    // Atualiza o estado quando o usuário responde ao pedido de permissão do Shizuku
    DisposableEffect(Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { _, _ -> shizuku = shizukuPronto() }
        Shizuku.addRequestPermissionResultListener(listener)
        onDispose { Shizuku.removeRequestPermissionResultListener(listener) }
    }

    // Seletor de pasta do sistema
    val seletorPasta = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val caminho = DestinoUtil.uriParaCaminho(uri)
            if (caminho != null) {
                destino = caminho
                prefs.edit().putString("destino", caminho).apply()
            } else {
                log.add("Não consegui converter a pasta escolhida. Digite o caminho manualmente.")
            }
        }
    }

    val visiveis = apps.filter { app ->
        (mostrarSistema || !app.isSistema) &&
            (filtro.isBlank() ||
                app.nome.contains(filtro, ignoreCase = true) ||
                app.pacote.contains(filtro, ignoreCase = true))
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text(
            text = "Acesso: " + when (modo) {
                Modo.ROOT -> "root"
                Modo.SHIZUKU -> "Shizuku"
                Modo.NENHUM -> "nenhum (instale o Shizuku ou use root)"
            },
            style = MaterialTheme.typography.bodyMedium
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                runCatching { Shizuku.requestPermission(1) }
            }) { Text("Permissão") }

            OutlinedButton(onClick = { seletorPasta.launch(null) }) { Text("Escolher pasta") }
        }

        OutlinedTextField(
            value = destino,
            onValueChange = {
                destino = it
                prefs.edit().putString("destino", it).apply()
            },
            label = { Text("Pasta de destino") },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OpcaoCheck("APK", opcoes.apk) { opcoes = opcoes.copy(apk = it) }
            OpcaoCheck("Dados", opcoes.dados) { opcoes = opcoes.copy(dados = it) }
            OpcaoCheck("Externo", opcoes.externo) { opcoes = opcoes.copy(externo = it) }
            OpcaoCheck("OBB", opcoes.obb) { opcoes = opcoes.copy(obb = it) }
        }

        OutlinedTextField(
            value = filtro,
            onValueChange = { filtro = it },
            label = { Text("Buscar app") },
            modifier = Modifier.fillMaxWidth()
        )

        OpcaoCheck("Mostrar apps do sistema", mostrarSistema) { mostrarSistema = it }

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(visiveis, key = { it.pacote }) { app ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = app.pacote in selecionados,
                        onCheckedChange = { marcado ->
                            selecionados = if (marcado) selecionados + app.pacote
                            else selecionados - app.pacote
                        }
                    )
                    Column {
                        Text(app.nome)
                        Text(app.pacote, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (rodando) {
            LinearProgressIndicator(progress = { progresso }, modifier = Modifier.fillMaxWidth())
        }
        if (status.isNotEmpty()) Text(status)

        Button(
            enabled = modo != Modo.NENHUM && !rodando && selecionados.isNotEmpty() && destino.isNotBlank(),
            onClick = {
                val alvo = selecionados.toList()
                val op = opcoes
                val dest = destino.trim()
                val modoAtual = modo
                scope.launch {
                    rodando = true
                    progresso = 0f
                    log.clear()
                    alvo.forEachIndexed { i, pacote ->
                        status = "Copiando $pacote (${i + 1}/${alvo.size})"
                        val resultado = withContext(Dispatchers.IO) {
                            BackupService.fazerBackup(pacote, dest, op, modoAtual)
                        }
                        log.add(resultado)
                        progresso = (i + 1f) / alvo.size
                    }
                    status = "Concluído: ${alvo.size} app(s)"
                    rodando = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Copiar ${selecionados.size} selecionado(s)")
        }

        if (log.isNotEmpty()) {
            Text(log.joinToString("\n\n"), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun OpcaoCheck(texto: String, marcado: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = marcado, onCheckedChange = onChange)
        Text(texto)
    }
}

package com.ethiostudy.ui.screens

import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ethiostudy.engine.LocalStudyEngine
import com.ethiostudy.engine.NativeOfflineEngine
import com.ethiostudy.engine.RethinkState
import com.ethiostudy.engine.RethinkStateMachine
import com.ethiostudy.engine.ThinkingMode
import com.ethiostudy.ui.theme.AccentGreen
import com.ethiostudy.ui.theme.Ink
import kotlinx.coroutines.launch
import io.github.hzkitty.RapidOCR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ChatScreen(
    engine: LocalStudyEngine,
    checkoutBaseUrl: String = "",
    deviceHash: String = "",
    offlineModel: NativeOfflineEngine? = null,
    stateMachine: RethinkStateMachine = remember { RethinkStateMachine() },
) {
    val context = LocalContext.current
    val input = remember { mutableStateOf("") }
    val response = remember { mutableStateOf("") }
    val status = remember { mutableStateOf("Ready") }
    val streaming = remember { mutableStateOf(false) }
    val thinkingMode = remember { mutableStateOf(ThinkingMode.FAST) }
    val plusMenu = remember { mutableStateOf(false) }
    val settings = remember { mutableStateOf(false) }
    val modelStatus = remember {
        mutableStateOf(
            when {
                offlineModel == null -> "Offline model unavailable"
                !offlineModel.supportedForDevice() -> "Requires 4 GB RAM"
                offlineModel.modelInstalled() -> "Offline model ready"
                else -> "Offline model not installed"
            }
        )
    }
    val recentChats = remember {
        mutableStateOf(listOf("New study chat", "Physics notes", "History revision"))
    }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                status.value = "Scanning image"
                try {
                    val bitmap = decodeBitmap(context, uri)
                    val text = withContext(Dispatchers.IO) {
                        RapidOCR.create(context).run(bitmap).strRes
                    }
                    input.value = text
                    status.value = "Text added to composer"
                } catch (_: Exception) {
                    status.value = "Image scan failed"
                }
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(280.dp).fillMaxHeight()) {
                Column(modifier = Modifier.padding(16.dp).fillMaxHeight()) {
                    Text("Real Chat", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = {
                        response.value = ""
                        input.value = ""
                        scope.launch { drawerState.close() }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("+ New chat")
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Recent chats", fontWeight = FontWeight.Bold)
                    recentChats.value.forEach { chat ->
                        Text(
                            chat,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    response.value = chat
                                    scope.launch { drawerState.close() }
                                }
                                .padding(vertical = 12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { settings.value = true }) {
                        Text("Settings")
                    }
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { scope.launch { drawerState.open() } }) {
                    Text("☰")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    modifier = Modifier
                        .border(2.dp, Ink, RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = AccentGreen.copy(alpha = 0.12f),
                ) {
                    Text("Offline Ready")
                }
            }

            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(
                    (response.value.ifBlank { "Start a study question" }) +
                        if (streaming.value) "▌" else "",
                    modifier = Modifier.padding(top = 24.dp),
                )
                Text(status.value)
            }

            if (plusMenu.value) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = {
                        plusMenu.value = false
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, modifier = Modifier.weight(1f)) {
                        Text("Scan image")
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { plusMenu.value = !plusMenu.value }) {
                    Text("+")
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                    value = input.value,
                    onValueChange = { input.value = it },
                    modifier = Modifier.weight(1f),
                    enabled = !streaming.value,
                    placeholder = { Text("Ask a study question") },
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (input.value.isBlank() || streaming.value) return@Button
                        val prompt = input.value
                        input.value = ""
                        response.value = ""
                        scope.launch {
                            stateMachine.run(engine, prompt, thinkingMode.value).collect { state ->
                                when (state) {
                                    RethinkState.Drafting -> {
                                        streaming.value = true
                                        status.value = "Drafting"
                                    }
                                    RethinkState.Reviewing -> status.value = "Rethinking"
                                    is RethinkState.Streaming -> response.value += state.text
                                    RethinkState.Done -> {
                                        streaming.value = false
                                        status.value = "Done"
                                    }
                                }
                            }
                        }
                    },
                    enabled = !streaming.value,
                ) {
                    Text("Send")
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                ThinkingMode.entries.forEach { mode ->
                    Button(
                        onClick = { thinkingMode.value = mode },
                        enabled = !streaming.value,
                        modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
                    ) {
                        Text(
                            when (mode) {
                                ThinkingMode.FAST -> "Fast"
                                ThinkingMode.BALANCED -> "Balanced"
                                ThinkingMode.THINKING -> "Thinking"
                            }
                        )
                    }
                }
            }
        }
    }

    if (settings.value) {
        AlertDialog(
            onDismissRequest = { settings.value = false },
            title = { Text("Settings") },
            text = {
                Column {
                    Text("Study model")
                    Text(modelStatus.value)
                    if (offlineModel != null &&
                        offlineModel.supportedForDevice() &&
                        !offlineModel.modelInstalled()
                    ) {
                        Button(onClick = {
                            scope.launch {
                                modelStatus.value = "Downloading"
                                try {
                                    offlineModel.downloadModel { progress ->
                                        modelStatus.value = "Downloading: $progress%"
                                    }
                                    modelStatus.value = "Offline model ready"
                                } catch (_: Exception) {
                                    modelStatus.value = "Download failed"
                                }
                            }
                        }) {
                            Text("Download study model")
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("OCR model")
                    Text("Rapid OCR ready")
                }
            },
            confirmButton = {
                TextButton(onClick = { settings.value = false }) {
                    Text("Done")
                }
            },
        )
    }
}

private fun decodeBitmap(context: android.content.Context, uri: Uri) =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }

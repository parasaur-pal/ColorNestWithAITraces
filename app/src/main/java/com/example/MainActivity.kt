package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.IntentCompat
import com.example.ui.ColorNestApp

class MainActivity : ComponentActivity() {
    private data class SharedBatch(val id: Long, val uris: List<Uri>)
    private var nextBatchId = 0L
    private val sharedBatches = mutableStateOf<List<SharedBatch>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            val shared = extractSharedUris(intent)
            if (shared.isNotEmpty()) {
                sharedBatches.value = sharedBatches.value + listOf(SharedBatch(nextBatchId++, shared))
            }
        }

        enableEdgeToEdge()
        setContent {
            ColorNestApp(
                incomingSharedUris = sharedBatches.value.firstOrNull()?.uris.orEmpty(),
                incomingSharedBatchId = sharedBatches.value.firstOrNull()?.id,
                onSharedUrisConsumed = { sharedBatches.value = sharedBatches.value.drop(1) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val shared = extractSharedUris(intent)
        if (shared.isNotEmpty()) {
            sharedBatches.value = sharedBatches.value + listOf(SharedBatch(nextBatchId++, shared))
        }
    }
}

internal fun extractSharedUris(intent: Intent?): List<Uri> {
    if (intent == null) return emptyList()
    val uris = LinkedHashSet<Uri>()
    when (intent.action) {
        Intent.ACTION_SEND -> {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.let { uris.add(it) }
        }
        Intent.ACTION_SEND_MULTIPLE -> {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.forEach { uris.add(it) }
        }
        else -> return emptyList()
    }
    intent.clipData?.let { clip ->
        for (i in 0 until clip.itemCount) {
            clip.getItemAt(i)?.uri?.let { uris.add(it) }
        }
    }
    return uris.toList()
}

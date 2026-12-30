package dev.darkfiber

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import dev.darkfiber.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state); enableEdgeToEdge()
        val kept = state?.getStringArrayList("stack")
        setContent { var app by remember { mutableStateOf(held) }
            LaunchedEffect(Unit) { if (app == null) { val a = withContext(Dispatchers.IO) { open(applicationContext) }; if (kept != null) a.nav.restore(kept); held = a; app = a } }
            app?.let { Root(it) } ?: Box(Modifier.fillMaxSize().background(STRANDS[0].color)) }
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); held?.let { out.putStringArrayList("stack", ArrayList(it.nav.save())) } }
    companion object { private var held: AppState? = null }
}

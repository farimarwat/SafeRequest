package com.farimarwat.saferequestexample

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import com.farimarwat.saferequestexample.ui.StepSwap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The sample's tests. To add one: add an entry here and its screen in [SampleApp]'s `when`.
 * The dashboard lists them in this order.
 */
enum class Demo(val title: String, val subtitle: String) {
    CONTACTS("Contacts", "GET + JSON decoding, pull to refresh"),
    DOWNLOAD("Download", "A 60 MB file to disk: progress, cancel, resume, SHA-256"),
}

// Page to page (owner motion rules): forward comes in from the right, Back goes the other way.

/** The app: the dashboard, or the test picked on it (null = dashboard). */
@Composable
fun SampleApp() {
    var open by rememberSaveable { mutableStateOf<Demo?>(null) }
    BackHandler(enabled = open != null) { open = null }
    StepSwap(
        target = open,
        direction = { _, to -> if (to != null) 1 else -1 },  // into a test: from the right; Back: from the left
        label = "page",
    ) { demo ->
        when (demo) {
            null -> DashboardScreen(onOpen = { open = it })
            Demo.CONTACTS -> UsersScreen(onBack = { open = null })
            Demo.DOWNLOAD -> DownloadScreen(onBack = { open = null })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardScreen(onOpen: (Demo) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("SafeRequest", fontWeight = FontWeight.SemiBold)
                        Text("Sample and tests", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            items(Demo.entries, key = { it.name }) { demo ->
                ElevatedCard(onClick = { onOpen(demo) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text(demo.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(demo.subtitle, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** The top bar of a test screen: title, subtitle and a back arrow to the dashboard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, subtitle: String, onBack: () -> Unit) {
    TopAppBar(
        title = {
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(BackArrow, contentDescription = "Back") }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

/** A plain back arrow (the sample has no icon library). Mirrored for right-to-left languages. */
private val BackArrow: ImageVector = ImageVector.Builder("Back", 24.dp, 24.dp, 24f, 24f, autoMirror = true)
    .path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round) {
        moveTo(20f, 12f); lineTo(4f, 12f)
        moveTo(10f, 6f); lineTo(4f, 12f); lineTo(10f, 18f)
    }
    .build()

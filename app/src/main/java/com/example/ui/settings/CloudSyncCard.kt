package com.example.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.cloud.CloudStreamState
import com.example.cloud.CloudSyncRepository
import com.example.cloud.CloudSyncViewModel
import com.example.cloud.GoogleSignInButton
import com.example.cloud.authStateFlow
import com.example.cloud.signOutWithCleanup
import com.example.data.AudioRepository
import com.example.data.SettingsRepository
import com.example.domain.OutputFormat
import com.example.domain.Preset
import androidx.compose.ui.draw.clip
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioType
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun CloudSyncCard(
    audioRepository: AudioRepository,
    settingsRepository: SettingsRepository,
    accentPalette: StudioAccentPalette,
    dynamicArtworkTint: Boolean,
    defaultFormat: OutputFormat,
    defaultPreset: Preset,
    lastCloudSyncMs: Long,
    onToastMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val context = LocalContext.current
    val firebaseAuth = remember(context) {
        val ready = runCatching {
            FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
        }.getOrDefault(false)
        if (ready) runCatching { Firebase.auth }.getOrNull() else null
    }
    val authFlow = remember(firebaseAuth) {
        firebaseAuth?.authStateFlow() ?: flowOf(null)
    }
    val currentUser by authFlow.collectAsState(initial = firebaseAuth?.currentUser)
    var authError by remember { mutableStateOf<String?>(null) }

    GroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (currentUser != null) Icons.Default.CloudDone else Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = Studio.formatSectionLabel("CLOUD SYNC & PROFILE"),
                    style = Studio.type.sectionLabel,
                    color = c.labelSecondary
                )
            }

            val user = currentUser
            if (firebaseAuth == null) {
                Text(
                    text = "Cloud Sync is not initialized for this build configuration. All tracks, playlists, and bookmarks remain safely stored locally on your device.",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
            } else if (user == null) {
                Text(
                    text = "Optional Google Sign-In syncs your track tags, transcripts, lyrics, AI insights, playlists, and bookmarks to Cloud Firestore. Large audio files stay private on your device.",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
                if (!authError.isNullOrBlank()) {
                    Text(
                        text = authError.orEmpty(),
                        style = StudioType.caption,
                        color = c.danger
                    )
                }
                GoogleSignInButton(
                    onAuthSuccess = {
                        authError = null
                        onToastMessage("Signed in to Cloud Sync.")
                    },
                    onAuthError = { msg -> authError = msg }
                )
            } else {
                key(user.uid) {
                    SignedInCloudSyncContent(
                        user = user,
                        audioRepository = audioRepository,
                        settingsRepository = settingsRepository,
                        accentPalette = accentPalette,
                        dynamicArtworkTint = dynamicArtworkTint,
                        defaultFormat = defaultFormat,
                        defaultPreset = defaultPreset,
                        lastCloudSyncMs = lastCloudSyncMs,
                        onToastMessage = onToastMessage
                    )
                }
            }
        }
    }
}

@Composable
private fun SignedInCloudSyncContent(
    user: FirebaseUser,
    audioRepository: AudioRepository,
    settingsRepository: SettingsRepository,
    accentPalette: StudioAccentPalette,
    dynamicArtworkTint: Boolean,
    defaultFormat: OutputFormat,
    defaultPreset: Preset,
    lastCloudSyncMs: Long,
    onToastMessage: (String) -> Unit
) {
    val c = Studio.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningOut by remember { mutableStateOf(false) }

    val cloudRepo = remember(context.applicationContext) { CloudSyncRepository(context.applicationContext) }
    val cloudVm: CloudSyncViewModel = viewModel(
        key = "cloud_sync_${user.uid}",
        factory = viewModelFactory {
            initializer {
                CloudSyncViewModel(repository = cloudRepo, currentUserId = user.uid)
            }
        }
    )

    val streamState by cloudVm.cloudSnapshot.collectAsStateWithLifecycle()
    val syncStatus by cloudVm.syncStatus.collectAsStateWithLifecycle()
    val syncCoverThumbnails by settingsRepository.syncCoverThumbnails.collectAsStateWithLifecycle(initialValue = true)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = user.displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
            style = StudioType.headline,
            color = c.label
        )
        user.email?.takeIf { it.isNotBlank() }?.let { email ->
            Text(text = email, style = StudioType.caption, color = c.labelSecondary)
        }

        Hairline()

        when (val st = streamState) {
            CloudStreamState.Loading -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = c.accent)
                    Text("Connecting to Firestore...", style = StudioType.caption, color = c.labelSecondary)
                }
            }
            is CloudStreamState.Error -> {
                Text(
                    text = "Cloud listener error: ${st.message}",
                    style = StudioType.caption,
                    color = c.danger
                )
            }
            is CloudStreamState.Success -> {
                val snap = st.data
                val coverLabel = if (syncStatus.coversCount > 0) " • ${syncStatus.coversCount} covers" else ""
                Text(
                    text = "Cloud Library: ${snap.tracks.size} tracks • ${snap.playlists.size} playlists • ${snap.bookmarks.size} bookmarks$coverLabel",
                    style = StudioType.footnote,
                    color = c.label
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = !syncStatus.isSyncing && !isSigningOut) {
                    scope.launch { settingsRepository.setSyncCoverThumbnails(!syncCoverThumbnails) }
                }
                .padding(vertical = 2.dp)
                .testTag("cloud_sync_covers_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(text = "Sync Cover Thumbnails", style = StudioType.subhead, color = c.label)
                Text(
                    text = "Compressed 256×256 WebP/JPEG artwork backed up per track",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }
            StudioSwitch(
                checked = syncCoverThumbnails,
                enabled = !syncStatus.isSyncing && !isSigningOut,
                onCheckedChange = { enabled ->
                    scope.launch { settingsRepository.setSyncCoverThumbnails(enabled) }
                }
            )
        }

        val effectiveLastSync = maxOf(lastCloudSyncMs, syncStatus.lastSyncedMs)
        if (effectiveLastSync > 0L) {
            Text(
                text = "Last synced: ${AudioRepository.formatDate(effectiveLastSync)}",
                style = StudioType.caption,
                color = c.labelSecondary
            )
        }

        syncStatus.statusMessage?.let { msg ->
            Text(text = msg, style = StudioType.caption, fontWeight = FontWeight.Medium, color = c.accent)
        }
        syncStatus.errorMessage?.let { err ->
            Text(text = err, style = StudioType.caption, color = c.danger)
        }

        PrimaryButton(
            text = if (syncStatus.isSyncing) "Syncing Library..." else "Sync Library Now",
            icon = Icons.Default.Sync,
            enabled = !syncStatus.isSyncing && !isSigningOut,
            onClick = {
                cloudVm.syncNow(
                    displayName = user.displayName.orEmpty().ifBlank { "Studio User" },
                    audioRepository = audioRepository,
                    settingsRepository = settingsRepository,
                    accentPalette = accentPalette,
                    dynamicArtworkTint = dynamicArtworkTint,
                    defaultFormat = defaultFormat,
                    defaultPreset = defaultPreset,
                    appContext = context.applicationContext,
                    syncCoverThumbnails = syncCoverThumbnails,
                    onCompleteMessage = onToastMessage
                )
            },
            modifier = Modifier.testTag("cloud_sync_now_button")
        )

        SecondaryButton(
            text = if (isSigningOut) "Signing Out..." else "Sign Out",
            icon = Icons.AutoMirrored.Filled.Logout,
            enabled = !syncStatus.isSyncing && !isSigningOut,
            onClick = {
                isSigningOut = true
                signOutWithCleanup(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = {
                        isSigningOut = false
                        onToastMessage("Signed out of Cloud Sync.")
                    }
                )
            },
            modifier = Modifier.testTag("cloud_sign_out_button")
        )
    }
}

package com.cyberbits.defcon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.cyberbits.defcon.ui.DefconRoot
import com.cyberbits.defcon.work.RefreshScheduler
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as DefconApp).container
        setContent { DefconRoot(container) }

        // Re-derives the sticky level and publishes it; null (no articles) keeps the last status.
        suspend fun publishStickyStatus() {
            container.fetchCoordinator.tickStickyLevel()?.let {
                container.appState.defconStatus.value = it
            }
        }

        lifecycleScope.launch {
            val now = System.currentTimeMillis()
            if (container.settingsRepository.needsRefresh(now)) {
                container.fetchPublishingState()
            } else {
                publishStickyStatus()
            }
            val interval = container.settingsRepository.current().refreshIntervalMinutes
            RefreshScheduler.schedule(applicationContext, interval)
        }

        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                lifecycleScope.launch { publishStickyStatus() }
            }
        })
    }
}

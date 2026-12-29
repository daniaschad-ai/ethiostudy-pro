package com.ethiostudy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import com.ethiostudy.BuildConfig
import com.ethiostudy.data.EntitlementEntity
import com.ethiostudy.data.StudyDatabase
import com.ethiostudy.engine.HybridStudyEngine
import com.ethiostudy.engine.LocalStudyEngine
import com.ethiostudy.engine.NativeOfflineEngine
import com.ethiostudy.ui.screens.ChatScreen
import com.ethiostudy.ui.theme.SketchbookTheme
import com.ethiostudy.unlock.LicenseVerifier
import kotlinx.coroutines.launch
import java.security.MessageDigest
import android.provider.Settings

class MainActivity : ComponentActivity() {
    private val offlineEngine by lazy { NativeOfflineEngine(applicationContext) }
    private val engine: LocalStudyEngine by lazy { HybridStudyEngine(local = offlineEngine) }
    private val database by lazy {
        Room.databaseBuilder(applicationContext, StudyDatabase::class.java, "ethiostudy.db")
            .addMigrations(StudyDatabase.MIGRATION_1)
            .build()
    }
    private val deviceHash by lazy {
        val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID)
            .orEmpty()
        MessageDigest.getInstance("SHA-256").digest(androidId.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleUnlockIntent(intent)
        setContent {
            SketchbookTheme {
                ChatScreen(
                    engine = engine,
                    checkoutBaseUrl = BuildConfig.CHECKOUT_BASE_URL,
                    deviceHash = deviceHash,
                    offlineModel = offlineEngine,
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleUnlockIntent(intent)
    }

    private fun handleUnlockIntent(intent: android.content.Intent?) {
        val token = LicenseVerifier.tokenFrom(intent?.data ?: return)
            ?: return
        val publicKey = BuildConfig.LICENSE_ED25519_PUBLIC_KEY
        if (publicKey.isBlank() ||
            !LicenseVerifier.verifyForDevice(token, publicKey, deviceHash)
        ) {
            return
        }

        lifecycleScope.launch {
            database.studyDao().saveEntitlement(
                EntitlementEntity(
                    isPro = true,
                    freeChatDate = java.time.LocalDate.now().toString(),
                    licenseToken = token,
                    verifiedAt = System.currentTimeMillis(),
                )
            )
        }
    }
}

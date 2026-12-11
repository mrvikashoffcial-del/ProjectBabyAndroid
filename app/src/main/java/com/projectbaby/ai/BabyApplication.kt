package com.projectbaby.ai

import android.app.Application
import com.projectbaby.ai.core.CapabilityMatrix
import com.projectbaby.ai.core.DeviceAutoOptimizer
import com.projectbaby.ai.core.PermissionManager
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Project Baby OS Application Entry Point.
 * Initializes Zero-Trust Vault, Universal Device Auto-Optimizer, Permission Hub,
 * and the 3-Layer Optional Capability Matrix safely with zero blocking on main thread.
 */
class BabyApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var vault: ZeroTrustVault
        private set
    lateinit var permissionManager: PermissionManager
        private set
    lateinit var deviceAutoOptimizer: DeviceAutoOptimizer
        private set
    lateinit var capabilityMatrix: CapabilityMatrix
        private set

    val babyDataDir: File by lazy {
        File(filesDir, "baby_data").apply { mkdirs() }
    }
    val voicesDir: File by lazy {
        File(babyDataDir, "voices").apply { mkdirs() }
    }
    val modelsDir: File by lazy {
        File(babyDataDir, "models").apply { mkdirs() }
    }
    val skillsDir: File by lazy {
        File(babyDataDir, "skills").apply { mkdirs() }
    }
    val exportsDir: File by lazy {
        File(babyDataDir, "exports").apply { mkdirs() }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Ensure SQLCipher native library is ready for encrypted memory database
        runCatching { System.loadLibrary("sqlcipher") }

        // Ensure sandbox directories exist
        babyDataDir
        voicesDir
        modelsDir
        skillsDir
        exportsDir

        // Initialize Batch 1 Core Zero-Trust & Optimization Subsystems
        vault = ZeroTrustVault(this)
        permissionManager = PermissionManager(this)
        deviceAutoOptimizer = DeviceAutoOptimizer(this)
        capabilityMatrix = CapabilityMatrix(this, permissionManager)

        // Run first-launch device auto-scan asynchronously if not cached yet
        applicationScope.launch {
            if (deviceAutoOptimizer.profile.value == null) {
                deviceAutoOptimizer.scanAndOptimize()
            }
            capabilityMatrix.refresh()
        }
    }

    companion object {
        @Volatile
        lateinit var instance: BabyApplication
            private set
    }
}
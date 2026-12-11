package com.projectbaby.ai.brain

import android.content.Context
import android.net.Uri
import com.projectbaby.ai.BabyApplication
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 1-Click AES-256-GCM Encrypted SAF .zip Backup & Restore for personality,
 * encrypted user profile, voiceprint, skills manifests, and exports.
 */
class BackupRestoreManager(
    context: Context,
    private val vault: ZeroTrustVault
) {
    private val appContext = context.applicationContext
    private val dataDir = BabyApplication.instance.babyDataDir

    suspend fun exportEncryptedBackup(destinationUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val zipOutBytes = ByteArrayOutputStream()
            var fileCount = 0

            ZipOutputStream(zipOutBytes).use { zos ->
                val targets = listOf(
                    File(dataDir, "personality.json"),
                    File(dataDir, "user_profile.json"),
                    File(dataDir, "voiceprint.bin"),
                    File(dataDir, "device_profile.json"),
                    File(dataDir, "offline_queue.json")
                )
                for (f in targets) {
                    if (f.exists() && f.isFile) {
                        zos.putNextEntry(ZipEntry(f.name))
                        zos.write(f.readBytes())
                        zos.closeEntry()
                        fileCount++
                    }
                }
                val skillsDir = BabyApplication.instance.skillsDir
                skillsDir.walkTopDown()
                    .filter { it.isFile && it.length() < 512 * 1024 }
                    .forEach { file ->
                        val rel = file.relativeTo(dataDir).path.replace('\\', '/')
                        zos.putNextEntry(ZipEntry(rel))
                        zos.write(file.readBytes())
                        zos.closeEntry()
                        fileCount++
                    }
            }

            val encryptedArchive = vault.encryptBytes(zipOutBytes.toByteArray())
            appContext.contentResolver.openOutputStream(destinationUri)?.use { os ->
                os.write(encryptedArchive)
            } ?: error("Cannot open destination SAF URI for writing.")

            "Encrypted backup saved ($fileCount files, ${encryptedArchive.size / 1024} KB)."
        }
    }

    suspend fun importEncryptedBackup(sourceUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val encrypted = appContext.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: error("Unable to read backup file.")
            val plainZip = vault.decryptBytes(encrypted)
            var restored = 0

            ZipInputStream(ByteArrayInputStream(plainZip)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val dest = File(dataDir, entry.name)
                        if (dest.canonicalPath.startsWith(dataDir.canonicalPath + File.separator)) {
                            dest.parentFile?.mkdirs()
                            dest.writeBytes(zis.readBytes())
                            restored++
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            "Encrypted backup restored cleanly ($restored files)."
        }
    }
}
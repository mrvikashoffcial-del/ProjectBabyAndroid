package com.projectbaby.ai.automation

import android.content.Context
import android.content.Intent
import com.projectbaby.ai.BabyApplication
import com.projectbaby.ai.brain.DecisionEngine
import com.projectbaby.ai.brain.ImpactChoice
import com.projectbaby.ai.security.SecurityHardening
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class SkillExecutionRoute {
    IN_APP_MANIFEST,
    TERMUX_BRIDGE,
    WEB_WEBHOOK
}

data class InstalledSkillManifest(
    val slug: String,
    val name: String,
    val repoFullName: String,
    val description: String,
    val htmlUrl: String,
    val route: SkillExecutionRoute = SkillExecutionRoute.IN_APP_MANIFEST,
    val installedAtMs: Long = System.currentTimeMillis()
)

class SkillStoreManager(
    private val context: Context,
    private val vault: ZeroTrustVault,
    private val decisionEngine: DecisionEngine
) {
    private val skillsRootDir: File = runCatching { BabyApplication.instance.skillsDir }
        .getOrElse { File(context.filesDir, "skills").apply { mkdirs() } }

    private val _installedSkills = MutableStateFlow<List<InstalledSkillManifest>>(emptyList())
    val installedSkills: StateFlow<List<InstalledSkillManifest>> = _installedSkills.asStateFlow()

    init {
        refreshInstalledSkills()
    }

    fun refreshInstalledSkills() {
        if (!skillsRootDir.exists()) skillsRootDir.mkdirs()
        val list = skillsRootDir.listFiles { f -> f.isDirectory }?.mapNotNull { dir ->
            val manifestFile = File(dir, "manifest.json")
            if (!manifestFile.exists()) return@mapNotNull null
            runCatching {
                val json = JSONObject(manifestFile.readText())
                InstalledSkillManifest(
                    slug = json.optString("slug", dir.name),
                    name = json.optString("name", dir.name),
                    repoFullName = json.optString("repoFullName", dir.name),
                    description = json.optString("description", ""),
                    htmlUrl = json.optString("htmlUrl", ""),
                    route = SkillExecutionRoute.entries.firstOrNull {
                        it.name == json.optString("route")
                    } ?: SkillExecutionRoute.IN_APP_MANIFEST,
                    installedAtMs = json.optLong("installedAtMs", manifestFile.lastModified())
                )
            }.getOrNull()
        }?.sortedByDescending { it.installedAtMs }.orEmpty()
        _installedSkills.value = list
    }

    suspend fun searchGitHubRepos(query: String): Result<List<GitHubRepoListing>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext Result.success(emptyList())
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val json = githubGetJson("https://api.github.com/search/repositories?q=$encoded&sort=stars&per_page=12")
            val items = json.optJSONArray("items") ?: return@runCatching emptyList()
            val results = ArrayList<GitHubRepoListing>(items.length())
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                results.add(parseRepoObject(obj))
            }
            results
        }
    }

    suspend fun inspectDirectRepoUrl(rawUrl: String): Result<GitHubRepoListing> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = rawUrl.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removeSuffix(".git")
                .trim('/')
            val parts = normalized.split('/')
            require(parts.size >= 2) { "Provide a valid GitHub repo URL (https://github.com/owner/repo)." }
            val owner = parts[0]
            val repo = parts[1]
            val obj = githubGetJson("https://api.github.com/repos/$owner/$repo")
            parseRepoObject(obj)
        }
    }

    suspend fun installSkill(
        repo: GitHubRepoListing,
        onSpeakAlert: ((String) -> Unit)? = null
    ): Result<InstalledSkillManifest> {
        val estimatedMb = (repo.sizeKb / 1024).coerceAtLeast(1)
        val impactChoice = decisionEngine.evaluateTierBImpact(
            title = "Install Skill: ${repo.fullName}",
            sizeMb = estimatedMb,
            estimatedRamMb = 32,
            lighterAlternativeLabel = "Install Manifest Only",
            onSpeakAlert = onSpeakAlert
        )
        if (impactChoice.name.contains("CANCEL", true) || impactChoice.name.contains("DENY", true) || impactChoice.name.contains("ABORT", true)) {
            return Result.failure(SecurityException("Skill install cancelled at Tier B impact check."))
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val slug = SecurityHardening.sanitizeSkillSlug(repo.fullName.ifBlank { repo.name })
                val targetDir = File(skillsRootDir, slug)
                require(SecurityHardening.isInsideDirectory(skillsRootDir, targetDir)) {
                    "Rejected unsafe skill target path."
                }
                targetDir.mkdirs()

                val manifest = InstalledSkillManifest(
                    slug = slug,
                    name = repo.name,
                    repoFullName = repo.fullName,
                    description = repo.description,
                    htmlUrl = repo.htmlUrl,
                    route = if (repo.language.equals("Python", true) || repo.language.equals("Shell", true)) {
                        SkillExecutionRoute.TERMUX_BRIDGE
                    } else {
                        SkillExecutionRoute.IN_APP_MANIFEST
                    }
                )
                val manifestJson = JSONObject().apply {
                    put("slug", manifest.slug)
                    put("name", manifest.name)
                    put("repoFullName", manifest.repoFullName)
                    put("description", manifest.description)
                    put("htmlUrl", manifest.htmlUrl)
                    put("route", manifest.route.name)
                    put("installedAtMs", manifest.installedAtMs)
                }
                File(targetDir, "manifest.json").writeText(manifestJson.toString(2))
                refreshInstalledSkills()
                manifest
            }
        }
    }

    suspend fun executeViaTermuxWithGate(command: String): Result<String> {
        val trimmed = command.trim()
        val validation = SecurityHardening.validateShellCommand(trimmed)
        val blocked = validation.toString().contains("allowed=false", ignoreCase = true) ||
            validation.toString().contains("isAllowed=false", ignoreCase = true)
        if (blocked) {
            return Result.failure(SecurityException("Shell command rejected by SecurityHardening: $validation"))
        }

        val approved = decisionEngine.requestTierCApproval(
            actionTitle = "Run Termux Command",
            details = trimmed,
            category = "termux_shell"
        )
        if (!approved) {
            return Result.failure(SecurityException("Termux execution denied by user."))
        }

        return runCatching {
            val intent = Intent().apply {
                setClassName("com.termux", "com.termux.app.RunCommandService")
                action = "com.termux.RUN_COMMAND"
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/sh")
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", trimmed))
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            }
            context.startService(intent)
            "Dispatched command to Termux RunCommandService."
        }
    }

    suspend fun removeSkillGuarded(slug: String): Result<String> {
        val safeSlug = SecurityHardening.sanitizeSkillSlug(slug)
        val approved = decisionEngine.requestTierCApproval(
            actionTitle = "Remove Installed Skill",
            details = "Delete skill folder \"$safeSlug\" permanently?",
            category = "skill_remove"
        )
        if (!approved) {
            return Result.failure(SecurityException("Skill removal cancelled by user."))
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val targetDir = File(skillsRootDir, safeSlug)
                require(SecurityHardening.isInsideDirectory(skillsRootDir, targetDir)) {
                    "Rejected unsafe delete path."
                }
                if (targetDir.exists()) targetDir.deleteRecursively()
                refreshInstalledSkills()
                "Removed skill $safeSlug."
            }
        }
    }

    private fun parseRepoObject(obj: JSONObject): GitHubRepoListing {
        val ownerObj = obj.optJSONObject("owner")
        return GitHubRepoListing(
            fullName = obj.optString("full_name", obj.optString("name", "unknown")),
            name = obj.optString("name", "unknown"),
            owner = ownerObj?.optString("login", "") ?: "",
            description = obj.optString("description", "").takeIf { it != "null" }.orEmpty(),
            htmlUrl = obj.optString("html_url", ""),
            cloneUrl = obj.optString("clone_url", ""),
            defaultBranch = obj.optString("default_branch", "main"),
            stars = obj.optInt("stargazers_count", 0),
            language = obj.optString("language", "Unknown").takeIf { it != "null" } ?: "Unknown",
            sizeKb = obj.optInt("size", 0)
        )
    }

    private fun githubGetJson(urlStr: String): JSONObject {
        val token = vault.getSecret("github_pat").trim()
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "ProjectBabyAndroid/1.0")
            if (token.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) error("GitHub API HTTP $code: ${text.take(150)}")
        return JSONObject(text.ifBlank { "{}" })
    }
}
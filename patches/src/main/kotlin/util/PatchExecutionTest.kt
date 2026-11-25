package util

import app.morphe.patcher.Patcher
import app.morphe.patcher.PatcherConfig
import app.morphe.patcher.PatcherResult
import app.morphe.patcher.dex.BytecodeMode
import app.morphe.patcher.dex.NoOpDexVerifier
import app.morphe.patcher.patch.Patch
import app.morphe.patcher.patch.loadPatchesFromJar
import app.morphe.patcher.resource.CpuArchitecture
import app.morphe.patches.shared.Constants
import app.morphe.patcher.apk.ApkMerger
import app.morphe.patcher.apk.ApkUtils
import app.morphe.patcher.apk.ApkUtils.applyTo
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.io.PrintStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * How a split container (.apkm/.xapk/.apks) becomes the patch workspace.
 *
 * DEX_ONLY: extract base.apk and fuse split classes*.dex into it (historical behavior).
 * FULL_BUNDLE: merge base plus every split into one standalone APK with the patcher's ApkMerger,
 *              so split-resident native libraries (the .so files under lib/<abi>/) are visible to rawResourcePatch.
 */
enum class SplitMergeMode {
    DEX_ONLY,
    FULL_BUNDLE,
}

private const val APK_OR_SPLIT_EXT = "(?:apk|apkm|xapk|apks)"

enum class TargetApp(
    val id: String,
    val appName: String,
    val packageName: String,
    val candidateFilenames: List<String>,
    val filePattern: Regex,
    val patchDirectoryPart: String,
    val referenceSha256: String = "",
    val splitMergeMode: SplitMergeMode = SplitMergeMode.DEX_ONLY,
) {
    // Register one entry per target app, e.g.:
    // EXAMPLE(
    //     id = "example",
    //     appName = "Example",
    //     packageName = Constants.EXAMPLE_PACKAGE_NAME,
    //     candidateFilenames = listOf("example_${Constants.EXAMPLE_TARGET_VERSION}.apk"),
    //     filePattern = Regex("(?i).*example.*\\.$APK_OR_SPLIT_EXT$"),
    //     patchDirectoryPart = "example",
    //     referenceSha256 = Constants.EXAMPLE_INPUT_SHA256,
    // ),
    INSTAGRAM(
        id = "instagram",
        appName = "Instagram",
        packageName = Constants.INSTAGRAM_PACKAGE_NAME,
        candidateFilenames = listOf(
            "com.instagram.android_${Constants.INSTAGRAM_TARGET_VERSION}.apkm",
            "instagram_${Constants.INSTAGRAM_TARGET_VERSION}.apkm",
        ),
        filePattern = Regex("(?i).*instagram.*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "instagram",
        referenceSha256 = Constants.INSTAGRAM_INPUT_SHA256,
    ),
    TWITTER(
        id = "twitter",
        appName = "X",
        packageName = Constants.TWITTER_PACKAGE_NAME,
        candidateFilenames = listOf(
            "twitter_${Constants.TWITTER_TARGET_VERSION}.apkm"
        ),
        filePattern = Regex("(?i).*twitter.*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "twitter",
        referenceSha256 = Constants.TWITTER_INPUT_SHA256,
    ),
    MOOVIT(
        id = "moovit",
        appName = "Moovit",
        packageName = Constants.MOOVIT_PACKAGE_NAME,
        candidateFilenames = listOf(
            "moovit_${Constants.MOOVIT_TARGET_VERSION}.apkm"
        ),
        filePattern = Regex("(?i).*(?:moovit|tranzmate).*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "moovit",
        referenceSha256 = Constants.MOOVIT_INPUT_SHA256,
    ),
    CAPCUT(
        id = "capcut",
        appName = "CapCut",
        packageName = Constants.CAPCUT_PACKAGE_NAME,
        candidateFilenames = listOf(
            "com.lemon.lvoverseas_${Constants.CAPCUT_TARGET_VERSION}.apk",
            "capcut_${Constants.CAPCUT_TARGET_VERSION}.apk",
        ),
        filePattern = Regex("(?i).*(?:capcut|lemon\\.lvoverseas).*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "capcut",
        referenceSha256 = Constants.CAPCUT_INPUT_SHA256,
    ),
    HEVY(
        id = "hevy",
        appName = "Hevy",
        packageName = Constants.HEVY_PACKAGE_NAME,
        candidateFilenames = listOf(
            "com.hevy_${Constants.HEVY_TARGET_VERSION}.apk",
            "com.hevy_${Constants.HEVY_TARGET_VERSION}.apkm",
        ),
        filePattern = Regex("(?i).*hevy.*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "hevy",
        referenceSha256 = Constants.HEVY_INPUT_SHA256,
    ),
    NOKOPRINT(
        id = "nokoprint",
        appName = "NokoPrint",
        packageName = Constants.NOKOPRINT_PACKAGE_NAME,
        candidateFilenames = listOf(
            "NokoPrint-Print-from-Phone_${Constants.NOKOPRINT_TARGET_VERSION}_apkcube.apks",
            "nokoprint_${Constants.NOKOPRINT_TARGET_VERSION}_apkcube.apks",
            "com.nokoprint_${Constants.NOKOPRINT_TARGET_VERSION}.apks",
            "nokoprint_${Constants.NOKOPRINT_TARGET_VERSION}.apks",
            "nokoprint_${Constants.NOKOPRINT_TARGET_VERSION}_orig.xapk",
            "NokoPrint+-+Print+from+Phone_${Constants.NOKOPRINT_TARGET_VERSION}_APKPure.xapk",
            "com.nokoprint_${Constants.NOKOPRINT_TARGET_VERSION}.xapk",
            "com.nokoprint_${Constants.NOKOPRINT_TARGET_VERSION}.apk",
            "nokoprint_${Constants.NOKOPRINT_TARGET_VERSION}.apk",
            "nokoprint.apks",
            "nokoprint.xapk",
            "nokoprint.apk",
        ),
        filePattern = Regex("(?i).*nokoprint.*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "nokoprint",
        referenceSha256 = Constants.NOKOPRINT_INPUT_SHA256,
    ),
    XIAOMI_EARBUDS(
        id = "xiaomi_earbuds",
        appName = "Xiaomi Earbuds",
        packageName = Constants.XIAOMI_EARBUDS_PACKAGE_NAME,
        candidateFilenames = listOf(
            "Xiaomi+Earbuds_${Constants.XIAOMI_EARBUDS_TARGET_VERSION}_APKPure.xapk",
            "Xiaomi+Earbuds_${Constants.XIAOMI_EARBUDS_TARGET_VERSION}.xapk",
            "com.mi.earphone_${Constants.XIAOMI_EARBUDS_TARGET_VERSION}.xapk",
            "com.mi.earphone_${Constants.XIAOMI_EARBUDS_TARGET_VERSION}.apkm",
            "com.mi.earphone_${Constants.XIAOMI_EARBUDS_TARGET_VERSION}.apk",
            "xiaomi_earbuds.xapk",
            "xiaomi_earbuds.apkm",
            "xiaomi_earbuds.apk",
            "earphone.xapk",
            "earphone.apkm",
            "earphone.apk",
        ),
        filePattern = Regex("(?i).*(?:earphone|earbuds).*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "xiaomi",
        referenceSha256 = Constants.XIAOMI_EARBUDS_INPUT_SHA256,
    ),
    SUBE(
        id = "sube",
        appName = "SUBE",
        packageName = Constants.SUBE_PACKAGE_NAME,
        candidateFilenames = listOf(
            "com.sube.app_${Constants.SUBE_TARGET_VERSION}.apkm",
            "sube_${Constants.SUBE_TARGET_VERSION}.apkm",
        ),
        filePattern = Regex("(?i).*(?:sube).*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "sube",
        referenceSha256 = Constants.SUBE_INPUT_SHA256,
    ),
    SDMSE(
        id = "sdmse",
        appName = "SD Maid SE",
        packageName = Constants.SDMSE_PACKAGE_NAME,
        candidateFilenames = listOf(
            "eu.darken.sdmse_${Constants.SDMSE_TARGET_VERSION}.apk",
            "sdmse_${Constants.SDMSE_TARGET_VERSION}.apk",
        ),
        filePattern = Regex("(?i).*(?:sdmse|sdmaid).*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "sdmse",
        referenceSha256 = Constants.SDMSE_INPUT_SHA256,
    ),
    IBISPAINT(
        id = "ibispaint",
        appName = "IbisPaint X",
        packageName = Constants.IBIS_PAINT_PACKAGE_NAME,
        candidateFilenames = listOf(
            "ibis-Paint-X_${Constants.IBIS_PAINT_TARGET_VERSION}_apkcube.apks",
            "ibispaint_${Constants.IBIS_PAINT_TARGET_VERSION}_apkcube.apks",
            "jp.ne.ibis.ibispaintx.app_${Constants.IBIS_PAINT_TARGET_VERSION}.apks",
            "ibispaint.apks",
            "ibis-paint-x-${Constants.IBIS_PAINT_TARGET_VERSION.replace('.', '-')}.xapk",
            "ibis-paint-x-${Constants.IBIS_PAINT_TARGET_VERSION.replace('.', '-')} (1).xapk",
            "ibis-paint-x_${Constants.IBIS_PAINT_TARGET_VERSION}.xapk",
            "ibispaint_${Constants.IBIS_PAINT_TARGET_VERSION}.xapk",
            "jp.ne.ibis.ibispaintx.app_${Constants.IBIS_PAINT_TARGET_VERSION}.xapk",
            "ibispaint.xapk",
            "ibispaint.apk",
        ),
        filePattern = Regex("(?i)^(?:jp\\.ne\\.ibis\\.ibispaintx\\.app|ibis[-_ ]paint(?:[-_ ]x)?|ibispaint)[-_a-z0-9. ()]*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "ibispaint",
        referenceSha256 = Constants.IBIS_PAINT_INPUT_SHA256,
        splitMergeMode = SplitMergeMode.FULL_BUNDLE,
    ),
    STRIDE(
        id = "stride",
        appName = "Stride",
        packageName = Constants.STRIDE_PACKAGE_NAME,
        candidateFilenames = listOf(
            "com.vythera.stride_${Constants.STRIDE_TARGET_VERSION}.apk",
            "Stride-${Constants.STRIDE_TARGET_VERSION}.apk",
            "Stride-1.0.16-Feedback-Loop.apk",
            "stride.apk",
        ),
        filePattern = Regex("(?i).*stride.*\\.$APK_OR_SPLIT_EXT$"),
        patchDirectoryPart = "stride",
        referenceSha256 = Constants.STRIDE_INPUT_SHA256,
    ),
    ;

    companion object {
        fun fromId(raw: String): TargetApp? {
            val normalized = raw.trim().lowercase().replace("-", "_")
            return entries.firstOrNull { it.id == normalized }
                ?: when (normalized) {
                    "earbuds", "earphone", "xiaomi" -> XIAOMI_EARBUDS
                    else -> null
                }
        }

        fun fromFileName(fileName: String): TargetApp? {
            val lower = fileName.lowercase()
            return entries.firstOrNull { lower.contains(it.id) || it.filePattern.containsMatchIn(fileName) }
        }
    }
}

// Tuning default for the warning only.
private const val DEFAULT_SLOW_PATCH_SECONDS = 15.0
private const val DEV_KEYSTORE_TYPE = "PKCS12"
private const val DEV_KEYSTORE_ALIAS = "morphe"
private const val DEV_KEYSTORE_PASSWORD = "morphepassword"
private const val DEV_KEYSTORE_SIGNER = "Morphe"
private const val APKM_SOURCE_DIR = "build/tmp/patcher-apkm-source"
private const val PATCHER_WORKSPACE_DIR = "build/tmp/patcher-test-workspace"

private const val AXML_TYPE_STRING_POOL = 0x001c0001
private const val AXML_TYPE_RESOURCE_MAP = 0x00080180
private const val AXML_TYPE_START_TAG = 0x00100102
private const val ANDROID_ATTR_VERSION_CODE = 0x0101021b

private fun hasInvalidZipPathSyntax(raw: String): Boolean {
    if (raw.isBlank() || raw.contains('\u0000')) return true
    if (raw.startsWith('/') || raw.startsWith('\\')) return true
    if (raw.endsWith('/') || raw.endsWith('\\')) return true
    return raw.length >= 2 && raw[0].isLetter() && raw[1] == ':'
}

private fun isZipPrefixAllowed(normalized: String, allowedPrefixes: List<String>?): Boolean {
    if (allowedPrefixes == null) return true
    val cleanPrefixes = allowedPrefixes.map { it.replace('\\', '/').trimEnd('/') }.filter { it.isNotEmpty() }
    return cleanPrefixes.any { prefix ->
        normalized == prefix || normalized.startsWith("$prefix/")
    }
}

private fun safeZipEntryName(raw: String, allowedPrefixes: List<String>? = null): String? {
    if (hasInvalidZipPathSyntax(raw)) return null
    val rawSegments = raw.split('/', '\\')
    if (rawSegments.any { it == ".." }) return null
    val segments = rawSegments.filter { it.isNotEmpty() && it != "." }
    if (segments.isEmpty()) return null
    val normalized = segments.joinToString("/")
    return if (isZipPrefixAllowed(normalized, allowedPrefixes)) normalized else null
}

private fun getDownloadDirectory(): File? {
    return try {
        val process = ProcessBuilder("xdg-user-dir", "DOWNLOAD").start()
        val dir = process.inputStream.bufferedReader().readText().trim()
        if (dir.isNotEmpty() && File(dir).isDirectory) File(dir) else null
    } catch (_: Exception) {
        null
    }
}

private fun getSearchDirectories(userHome: String): List<File> {
    val dirs = listOfNotNull(
        File("candidate_apks"),
        File("../candidate_apks"),
        File("."),
        File(".."),
        getDownloadDirectory(),
        File(userHome, "Downloads"),
        File(userHome, "Descargas"),
        File(userHome, "candidate_apks"),
    )
    return dirs.distinctBy { it.absolutePath }.filter { it.isDirectory }
}

private fun findNamedCandidateApk(target: TargetApp, searchDirs: List<File>): File? {
    for (dir in searchDirs) {
        val hit = target.candidateFilenames
            .map { File(dir, it) }
            .firstOrNull { it.exists() && it.isFile }
        if (hit != null) return hit
    }
    return null
}

private fun findPatternMatchedApk(target: TargetApp, searchDirs: List<File>): File? {
    for (dir in searchDirs) {
        // Never fall back to an output of a previous run: re-patching a patched APK hides fingerprint drift.
        val matched = dir.listFiles { f ->
            f.isFile && target.filePattern.containsMatchIn(f.name) && !f.name.contains("patched", ignoreCase = true)
        }?.maxByOrNull { it.lastModified() }
        if (matched != null) return matched
    }
    return null
}

private fun findApkForTarget(target: TargetApp, searchDirs: List<File>): File? =
    findNamedCandidateApk(target, searchDirs) ?: findPatternMatchedApk(target, searchDirs)

private fun detectTargetFromGit(): TargetApp? {
    return try {
        val process = ProcessBuilder("git", "status", "--porcelain").start()
        val modifiedPatches = process.inputStream.bufferedReader().readLines()
            .map { it.substring(3).trim() }
            .filter { it.contains("patches/src/main/kotlin/app/morphe/patches/") }
        TargetApp.entries.firstOrNull { target ->
            modifiedPatches.any { it.contains("/${target.patchDirectoryPart}/") }
        }
    } catch (_: Exception) {
        null
    }
}

private fun findToolInPath(toolName: String): File? =
    System.getenv("PATH")?.split(File.pathSeparator)
        ?.map { File(it, toolName) }
        ?.firstOrNull { it.isFile && it.canExecute() }

private fun resolveAndroidSdkRoots(): List<String> {
    val userHome = System.getProperty("user.home") ?: "."
    return listOfNotNull(
        System.getenv("ANDROID_HOME"),
        System.getenv("ANDROID_SDK_ROOT"),
        File(userHome, "Android/Sdk").takeIf { it.exists() }?.absolutePath,
        File(userHome, "Library/Android/sdk").takeIf { it.exists() }?.absolutePath,
    )
}

private fun parseBuildToolsVersionScore(dirName: String): Int {
    val parts = dirName.split('.').mapNotNull { it.toIntOrNull() }
    return parts.getOrElse(0) { 0 } * 10000 + parts.getOrElse(1) { 0 } * 100 + parts.getOrElse(2) { 0 }
}

private fun findAndroidBuildTool(toolName: String): File? {
    findToolInPath(toolName)?.let { return it }
    for (sdk in resolveAndroidSdkRoots()) {
        val buildToolsDir = File(sdk, "build-tools")
        if (!buildToolsDir.isDirectory) continue
        val latestTools = buildToolsDir.listFiles()?.filter { it.isDirectory }
            ?.maxByOrNull { parseBuildToolsVersionScore(it.name) }
            ?: continue
        val tool = File(latestTools, toolName)
        if (tool.isFile && tool.canExecute()) return tool
    }
    return null
}

private fun readAxmlUtf8String(data: ByteArray, sAddr: Int): String {
    var p = sAddr
    if (p >= data.size) return ""
    p += if ((data[p].toInt() and 0x80) != 0) 2 else 1
    if (p >= data.size) return ""
    p += if ((data[p].toInt() and 0x80) != 0) 2 else 1
    var end = p
    while (end < data.size && data[end] != 0.toByte()) end++
    return String(data, p, (end - p).coerceAtLeast(0), Charsets.UTF_8)
}

private fun readAxmlUtf16String(data: ByteArray, bb: ByteBuffer, sAddr: Int): String {
    if (sAddr + 2 > data.size) return ""
    val u16len = bb.getShort(sAddr).toInt() and 0xFFFF
    val p = if ((u16len and 0x8000) != 0) sAddr + 4 else sAddr + 2
    val byteLen = (u16len and 0x7FFF) * 2
    return if (p + byteLen <= data.size && byteLen >= 0) {
        String(data, p, byteLen, Charsets.UTF_16LE)
    } else {
        ""
    }
}

private fun findStringPoolVersionCodeIndex(data: ByteArray, bb: ByteBuffer, pos: Int, spSize: Int): Int {
    val stringCount = bb.getInt(pos + 8)
    val isUtf8 = (bb.getInt(pos + 16) and (1 shl 8)) != 0
    val stringsStart = pos + bb.getInt(pos + 20)
    for (i in 0 until stringCount) {
        if (pos + 28 + (i + 1) * 4 > pos + spSize) break
        val sAddr = stringsStart + bb.getInt(pos + 28 + i * 4)
        if (sAddr !in 0 until data.size) continue
        val str = if (isUtf8) readAxmlUtf8String(data, sAddr) else readAxmlUtf16String(data, bb, sAddr)
        if (str == "versionCode") return i
    }
    return -1
}

private fun findResourceMapVersionCodeIndex(data: ByteArray, bb: ByteBuffer, startPos: Int): Pair<Int, Int> {
    if (startPos + 8 > data.size) return -1 to startPos
    val resMapType = bb.getInt(startPos)
    val resMapSize = bb.getInt(startPos + 4)
    if (resMapType != AXML_TYPE_RESOURCE_MAP || resMapSize <= 8) return -1 to startPos
    val resCount = (resMapSize - 8) / 4
    var foundIdx = -1
    for (i in 0 until resCount) {
        if (startPos + 8 + i * 4 + 4 > data.size) break
        if (bb.getInt(startPos + 8 + i * 4) == ANDROID_ATTR_VERSION_CODE) {
            foundIdx = i
            break
        }
    }
    return foundIdx to (startPos + resMapSize)
}

private fun patchManifestStartTagVersionCode(
    data: ByteArray,
    bb: ByteBuffer,
    startPos: Int,
    versionCodeStringIdx: Int,
    versionCodeResIdx: Int,
    newVersionCode: Int,
): ByteArray {
    var pos = startPos
    while (pos + 36 <= data.size) {
        val chunkType = bb.getInt(pos)
        val chunkSize = bb.getInt(pos + 4)
        if (chunkType == AXML_TYPE_START_TAG) {
            val attrStart = bb.getShort(pos + 24).toInt() and 0xFFFF
            val attrSize = (bb.getShort(pos + 26).toInt() and 0xFFFF).coerceAtLeast(20)
            val attrCount = bb.getShort(pos + 28).toInt() and 0xFFFF
            var attrOffset = pos + 16 + attrStart
            for (i in 0 until attrCount) {
                if (attrOffset + 20 > data.size) break
                val nameIdx = bb.getInt(attrOffset + 4)
                val matchesName = (versionCodeStringIdx != -1 && nameIdx == versionCodeStringIdx) ||
                    (versionCodeResIdx != -1 && nameIdx == versionCodeResIdx)
                val aType = bb.getInt(attrOffset + 12)
                val isIntType = (aType and 0x10000000) != 0 || aType == 0x10000008
                if (matchesName || (versionCodeStringIdx == -1 && versionCodeResIdx == -1 && isIntType)) {
                    bb.putInt(attrOffset + 16, newVersionCode)
                    return data
                }
                attrOffset += attrSize
            }
            return data
        }
        if (chunkSize <= 0) break
        pos += chunkSize
    }
    return data
}

private fun setBinaryXmlVersionCode(data: ByteArray, newVersionCode: Int): ByteArray {
    if (data.size < 40) return data
    val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    val spPos = 8
    val spType = bb.getInt(spPos)
    val spSize = bb.getInt(spPos + 4)
    if (spType != AXML_TYPE_STRING_POOL || spSize <= 0 || spPos + spSize > data.size) return data

    val versionCodeStringIdx = findStringPoolVersionCodeIndex(data, bb, spPos, spSize)
    val (versionCodeResIdx, nextPos) = findResourceMapVersionCodeIndex(data, bb, spPos + spSize)
    return patchManifestStartTagVersionCode(data, bb, nextPos, versionCodeStringIdx, versionCodeResIdx, newVersionCode)
}

private fun persistentKeyStoreFile(): File {
    val xdg = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
    val base = if (xdg != null) File(xdg, "morphe") else File(System.getProperty("user.home") ?: ".", ".config/morphe")
    return File(base, "morphe-device.p12")
}

private fun ensurePkcs12KeyStore(keystoreFile: File) {
    if (keystoreFile.exists() && keystoreFile.length() > 0L) return
    keystoreFile.parentFile?.mkdirs()
    val keytoolBin = File(System.getProperty("java.home"), "bin/keytool").takeIf { it.canExecute() }
        ?: findToolInPath("keytool")
        ?: File("/usr/bin/keytool").takeIf { it.canExecute() }
        ?: return
    val proc = ProcessBuilder(
        keytoolBin.absolutePath,
        "-genkeypair",
        "-keystore", keystoreFile.absolutePath,
        "-storetype", DEV_KEYSTORE_TYPE,
        "-alias", DEV_KEYSTORE_ALIAS,
        "-keyalg", "RSA",
        "-keysize", "2048",
        "-validity", "10000",
        "-storepass", DEV_KEYSTORE_PASSWORD,
        "-keypass", DEV_KEYSTORE_PASSWORD,
        "-dname", "CN=Morphe",
    ).start()
    val exit = proc.waitFor()
    if (exit != 0) {
        println("[WARN] keytool failed with exit code $exit; keystore may not be valid.")
    }
}

private fun verifyInputVersion(
    patcher: Patcher,
    targetPatches: Set<Patch>,
    targetApp: TargetApp,
    inputFile: File,
) {
    val packageMetadata = patcher.context.packageMetadata
    val versionName = packageMetadata.versionName
    val versionCode = packageMetadata.versionCode

    val expectedVersions = targetPatches
        .flatMap { it.compatibility.orEmpty() }
        .filter { it.packageName == targetApp.packageName }
        .flatMap { it.targets }
        .mapNotNull { it.version }
        .toSet()

    if (expectedVersions.isEmpty()) {
        println("[INFO] Version check skipped: selected patches declare no target version.")
        return
    }

    if (versionName in expectedVersions) {
        println("[INFO] Input version $versionName (versionCode $versionCode) matches target.")
        return
    }

    if (System.getProperty("allowVersionMismatch").toBoolean()) {
        println("[WARN] Version mismatch allowed: input $versionName, expected $expectedVersions.")
        return
    }

    patcher.close()
    error("Input APK ${inputFile.name} version '$versionName' does not match expected target version(s) $expectedVersions. Pass -Papk=<path to the target version> or -PallowVersionMismatch=true for differential runs on other versions.")
}

private fun verifyInputDigest(
    patcher: Patcher,
    targetApp: TargetApp,
    inputFile: File,
) {
    if (targetApp.referenceSha256.isEmpty()) return

    val actualSha256 = sha256FileHex(inputFile)
    if (actualSha256.equals(targetApp.referenceSha256, ignoreCase = true)) {
        println("[INFO] Input digest matches reference.")
        return
    }

    val mismatchDetail = "Input digest mismatch: expected ${targetApp.referenceSha256} actual $actualSha256 (${inputFile.name}). Pass -Papk=<correct file> or -PallowVersionMismatch=true for differential runs on other versions."
    println("[WARN] $mismatchDetail")

    if (System.getProperty("apkDigestEnforce").toBoolean()) {
        patcher.close()
        error(mismatchDetail)
    }
}

private val RUNNER_PREFIXES = listOf(
    "[PASS]", "[FAIL]", "[WARN]", "[INFO]", "[EXEC]",
    "[BUILD]", "[PACK]", "[DONE]", "Loaded ", "Detected ",
)

private val PATCH_SKIP_PATTERN = Regex("""(?<!\d )\bskipped\b|\bskipping\b|\bnot found\b""", RegexOption.IGNORE_CASE)

private fun isPatchSkipLine(line: String): Boolean {
    val trimmed = line.trim()
    if (RUNNER_PREFIXES.any { trimmed.startsWith(it) }) return false
    val lower = trimmed.lowercase()
    if (lower.contains("fingerprint")) return false
    return PATCH_SKIP_PATTERN.containsMatchIn(line)
}

private val SPLIT_CONTAINER_EXTENSIONS = setOf("apkm", "xapk", "apks")

private fun isSplitContainerName(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in SPLIT_CONTAINER_EXTENSIONS
}

private fun normalizedEntryBasename(entryName: String): String? {
    val safeName = safeZipEntryName(entryName) ?: return null
    return safeName.substringAfterLast('/')
}

private fun resolveBaseApkEntry(
    zip: java.util.zip.ZipFile,
    packageName: String,
): java.util.zip.ZipEntry? {
    val apkEntries = zip.entries().asSequence()
        .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) && safeZipEntryName(it.name) != null }
        .toList()
    return apkEntries.firstOrNull { it.name.equals("base.apk", ignoreCase = true) }
        ?: apkEntries.firstOrNull { normalizedEntryBasename(it.name)?.equals("base.apk", ignoreCase = true) == true }
        ?: apkEntries.firstOrNull { entry ->
            val base = normalizedEntryBasename(entry.name) ?: return@firstOrNull false
            base.equals("base-master.apk", ignoreCase = true) ||
                base.equals("$packageName.apk", ignoreCase = true)
        }
        ?: apkEntries.filter { entry ->
            val base = normalizedEntryBasename(entry.name) ?: return@filter false
            base.contains("base", ignoreCase = true) ||
                base.startsWith(packageName, ignoreCase = true)
        }.maxByOrNull { it.size }
        ?: apkEntries.maxByOrNull { it.size }
}

private data class SigningContext(
    val zipalignBin: File?,
    val apksignerBin: File?,
    val supports16k: Boolean,
    val keystoreFile: File,
) {
    val canUseSdkTools: Boolean
        get() = zipalignBin != null && apksignerBin != null && keystoreFile.exists() && keystoreFile.length() > 0L
}

private data class PatchRunSummary(
    val totalPatches: Int,
    val successfulPatches: Int,
    val failedPatches: Int,
    val failures: List<String>,
    val patchTimings: List<Pair<String, Long>>,
)

private class InterceptingOutputStream(
    private val delegate: OutputStream,
    private val pendingSmaliErrors: MutableList<String>,
    private val fingerprintErrors: MutableList<String>,
    private val pendingSkipLines: MutableList<String>,
) : OutputStream() {
    private val buffer = ByteArrayOutputStream()
    private val smaliErrorPattern = Regex("""^\[\d+,\d+] .+""")

    override fun write(b: Int) {
        delegate.write(b)
        if (b == '\n'.code) {
            flushLine()
        } else if (b != '\r'.code) {
            buffer.write(b)
        }
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        delegate.write(b, off, len)
        for (i in off until off + len) {
            val byte = b[i]
            if (byte == '\n'.code.toByte()) {
                flushLine()
            } else if (byte != '\r'.code.toByte()) {
                buffer.write(byte.toInt())
            }
        }
    }

    override fun flush() = delegate.flush()

    override fun close() {
        if (buffer.size() > 0) flushLine()
        delegate.close()
    }

    private fun flushLine() {
        checkLine(buffer.toString("UTF-8"))
        buffer.reset()
    }

    private fun checkLine(line: String) {
        val trimmed = line.trim()
        if (smaliErrorPattern.matches(trimmed)) {
            pendingSmaliErrors.add(trimmed)
            return
        }
        if (isRunnerDiagnosticPrefix(line)) return
        val lower = line.lowercase()
        if (lower.contains("failed to match the fingerprint") || lower.contains("fingerprint mismatch")) {
            fingerprintErrors.add(trimmed)
        }
        if (isPatchSkipLine(line)) {
            pendingSkipLines.add(trimmed)
        }
    }

    private fun isRunnerDiagnosticPrefix(line: String): Boolean =
        line.startsWith("Detected Fingerprint Failures:") ||
            line.startsWith("[ERROR]") ||
            line.startsWith("FINAL PATCHING RESULT")
}

private fun resolveTargetAndApk(args: Array<String>, searchDirs: List<File>): Pair<TargetApp, File> {
    val explicitApkArg = args.firstOrNull {
        it.endsWith(".apk", ignoreCase = true) || isSplitContainerName(it) || File(it).isFile
    } ?: System.getenv("TARGET_APK_PATH") ?: System.getProperty("targetApk") ?: System.getProperty("apk")

    val explicitTargetArg = args.firstOrNull { TargetApp.fromId(it) != null }
        ?: System.getenv("TARGET_APP")
        ?: System.getProperty("targetApp")
        ?: System.getProperty("app")

    val explicitTarget = explicitTargetArg?.let { raw ->
        TargetApp.fromId(raw) ?: error("Unknown target app '$raw'. Valid values: ${TargetApp.entries.joinToString { it.id }}.")
    }

    val explicitApkFile = explicitApkArg?.let { raw ->
        val direct = File(raw)
        if (direct.isFile) direct else File("..", raw).takeIf { it.isFile } ?: direct
    }

    if (explicitApkFile != null && explicitApkFile.isFile) {
        val resolvedTarget = explicitTarget
            ?: TargetApp.fromFileName(explicitApkFile.name)
            ?: error("Could not infer target app for APK: ${explicitApkFile.name}. Specify app via -Papp=<target> or args.")
        return resolvedTarget to explicitApkFile
    }

    val resolvedTarget = explicitTarget
        ?: detectTargetFromGit()
        ?: TargetApp.entries.firstOrNull { findApkForTarget(it, searchDirs) != null }
        ?: error("No target app resolved. Register it in TargetApp and pass -Papp=<id> or -Papk=<path>.")
    val resolvedApk = findApkForTarget(resolvedTarget, searchDirs)
        ?: error("Target APK not found for ${resolvedTarget.appName} in search dirs: ${searchDirs.joinToString { it.absolutePath }}. Set TARGET_APK_PATH or -Papk=...")
    return resolvedTarget to resolvedApk
}

private fun resolvePatchBundle(): File {
    val libsDir = File("build/libs/")
    if (!libsDir.isDirectory) {
        error("No patch bundle (.mpp) found in build/libs/. Run ./gradlew buildAndroid first, then retry.")
    }
    val candidates = libsDir.listFiles { file ->
        !file.name.contains("javadoc") && !file.name.contains("sources") && file.name.endsWith(".mpp")
    } ?: error("No patch bundle (.mpp) found in build/libs/. Run ./gradlew buildAndroid first, then retry.")
    return candidates.maxByOrNull { it.lastModified() }
        ?: error("No patch bundle (.mpp) found in build/libs/. Run ./gradlew buildAndroid first, then retry.")
}

private fun selectTargetPatches(
    patchFile: File,
    targetApp: TargetApp,
    patchNameFilter: String?,
): Set<Patch> {
    val allPatches = loadPatchesFromJar(setOf(patchFile))
    val targetPatches = allPatches.filter { patch ->
        val cp = patch.compatibility
        val matchesApp = if (cp == null) {
            !patchNameFilter.isNullOrEmpty() && patch.name.equals(patchNameFilter, ignoreCase = true)
        } else {
            cp.any { it.packageName == targetApp.packageName }
        }
        val matchesName = patchNameFilter.isNullOrEmpty() || patch.name.equals(patchNameFilter, ignoreCase = true)
        matchesApp && matchesName
    }.toSet()

    require(targetPatches.isNotEmpty()) {
        "No patches found in ${patchFile.name} for target ${targetApp.appName} (${targetApp.packageName})" +
            if (!patchNameFilter.isNullOrEmpty()) " matching '$patchNameFilter'" else ""
    }
    return targetPatches
}

private fun forceBooleanPatchOptions(targetPatches: Set<Patch>) {
    if (!System.getProperty("allOptions").toBoolean()) return
    var forced = 0
    for (patch in targetPatches) {
        patch.options.values.filter { it.default is Boolean }.forEach { option ->
            patch.options[option.name] = true
            forced++
        }
    }
    println("[INFO] allOptions: forced $forced boolean patch option(s) to true.")
}

private fun unquoteOptionValue(rawValue: String): String {
    val hasDoubleQuotes = rawValue.startsWith("\"") && rawValue.endsWith("\"") && rawValue.length >= 2
    val hasSingleQuotes = rawValue.startsWith("'") && rawValue.endsWith("'") && rawValue.length >= 2
    return if (hasDoubleQuotes || hasSingleQuotes) rawValue.substring(1, rawValue.length - 1) else rawValue
}

private fun applyStringPatchOptions(targetPatches: Set<Patch>) {
    val patchOptionsProperty = System.getProperty("patchOptions")?.trim()
    if (patchOptionsProperty.isNullOrEmpty()) return
    var applied = 0
    for (entry in patchOptionsProperty.split(",")) {
        val sep = entry.indexOf('=')
        if (sep <= 0) continue
        val optKey = entry.substring(0, sep).trim()
        if (optKey.isEmpty()) continue
        val optValue = unquoteOptionValue(entry.substring(sep + 1))
        targetPatches.forEach { patch ->
            patch.options.values
                .filter { it.default !is Boolean && (it.default is String || it.type.toString().contains("String")) }
                .filter { it.name == optKey || it.key == optKey }
                .forEach { option ->
                    try {
                        patch.options[option.name] = optValue
                        applied++
                    } catch (_: Exception) {
                    }
                }
        }
    }
    println("[INFO] patchOptions: applied $applied string patch option(s).")
}

private fun collectSplitDexes(apkmZip: java.util.zip.ZipFile, baseEntryName: String): List<ByteArray> {
    val splitApkEntries = apkmZip.entries().asSequence()
        .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) && it.name != baseEntryName }
        .sortedBy { it.name }
        .toList()
    val dexPattern = Regex("^classes\\d*\\.dex$")
    val splitDexes = mutableListOf<ByteArray>()
    for (splitEntry in splitApkEntries) {
        apkmZip.getInputStream(splitEntry).use { splitStream ->
            java.util.zip.ZipInputStream(splitStream).use { splitZip ->
                val currentSplitDexes = mutableListOf<Pair<String, ByteArray>>()
                var entry = splitZip.nextEntry
                while (entry != null) {
                    val safeName = if (!entry.isDirectory) safeZipEntryName(entry.name) else null
                    if (safeName != null && dexPattern.matches(safeName)) {
                        currentSplitDexes.add(safeName to splitZip.readBytes())
                    }
                    entry = splitZip.nextEntry
                }
                currentSplitDexes.sortBy { it.first }
                splitDexes.addAll(currentSplitDexes.map { it.second })
            }
        }
    }
    return splitDexes
}

private fun appendSplitDexesToBaseApk(extractedBase: File, splitDexes: List<ByteArray>) {
    if (splitDexes.isEmpty()) return
    var maxDexIndex = 1
    val dexPattern = Regex("^classes(\\d*)\\.dex$")
    java.util.zip.ZipFile(extractedBase).use { baseZip ->
        baseZip.entries().asSequence().forEach { entry ->
            val match = dexPattern.matchEntire(entry.name) ?: return@forEach
            val idx = if (match.groupValues[1].isEmpty()) 1 else match.groupValues[1].toInt()
            if (idx > maxDexIndex) maxDexIndex = idx
        }
    }
    val uri = java.net.URI.create("jar:" + extractedBase.toURI())
    java.nio.file.FileSystems.newFileSystem(uri, mapOf("create" to "false")).use { fs ->
        for (dexBytes in splitDexes) {
            maxDexIndex++
            java.nio.file.Files.write(fs.getPath("classes$maxDexIndex.dex"), dexBytes)
        }
    }
    println("[CONTAINER] Merged ${splitDexes.size} DEX file(s) from split APK(s) into base.apk (total DEX files: $maxDexIndex)")
}

private fun prepareWorkspaceApk(apkFile: File, targetApp: TargetApp): File {
    if (!isSplitContainerName(apkFile.name)) return apkFile
    val apkmExtractDir = File(APKM_SOURCE_DIR).absoluteFile
    apkmExtractDir.deleteRecursively()
    apkmExtractDir.mkdirs()

    if (targetApp.splitMergeMode == SplitMergeMode.FULL_BUNDLE) {
        val mergedApk = File(apkmExtractDir, "merged-base.apk")
        println("[CONTAINER] Merging every split of ${apkFile.name} into a single APK via ApkMerger...")
        ApkMerger().merge(apkFile, mergedApk)
        if (!mergedApk.isFile || mergedApk.length() == 0L) {
            error("[CONTAINER] ApkMerger produced no output for ${apkFile.name}")
        }
        println("[CONTAINER] Merged bundle APK: ${mergedApk.name} (${mergedApk.length()} bytes)")
        return mergedApk
    }

    val extractedBase = File(apkmExtractDir, "base.apk")
    java.util.zip.ZipFile(apkFile).use { apkmZip ->
        val baseEntry = resolveBaseApkEntry(apkmZip, targetApp.packageName)
            ?: error("No base APK found in bundle: ${apkFile.name}")
        val splitDexes = collectSplitDexes(apkmZip, baseEntry.name)
        apkmZip.getInputStream(baseEntry).use { input ->
            extractedBase.outputStream().buffered().use { output -> input.copyTo(output) }
        }
        appendSplitDexesToBaseApk(extractedBase, splitDexes)
    }
    return extractedBase
}

private fun buildSigningContext(): SigningContext {
    val zipalignBin = findAndroidBuildTool("zipalign")
    val apksignerBin = findAndroidBuildTool("apksigner")
    val buildToolsMajor = zipalignBin?.parentFile?.name?.split('.')?.firstOrNull()?.toIntOrNull() ?: 0
    val keystoreFile = persistentKeyStoreFile()
    ensurePkcs12KeyStore(keystoreFile)
    return SigningContext(zipalignBin, apksignerBin, buildToolsMajor >= 35, keystoreFile)
}

private fun runProcessChecked(args: List<String>, failureMessage: String) {
    val exit = ProcessBuilder(args).inheritIO().start().waitFor()
    if (exit != 0) error("$failureMessage with exit code $exit")
}

private fun alignAndSignApk(
    inputApk: File,
    outputApk: File,
    ctx: SigningContext,
    splitLabel: String? = null,
) {
    val isSplit = splitLabel != null
    if (ctx.canUseSdkTools) {
        if (!isSplit) {
            val alignMode = if (ctx.supports16k) "16 KB page alignment (-P 16 4)" else "4-byte alignment"
            println("\n[ALIGN] Running $alignMode via zipalign...")
        }
        val alignArgs = if (ctx.supports16k) {
            listOf(ctx.zipalignBin!!.absolutePath, "-f", "-P", "16", "4", inputApk.absolutePath, outputApk.absolutePath)
        } else {
            listOf(ctx.zipalignBin!!.absolutePath, "-f", "4", inputApk.absolutePath, outputApk.absolutePath)
        }
        val alignErr = if (isSplit) "zipalign failed for split $splitLabel" else "zipalign failed"
        runProcessChecked(alignArgs, alignErr)

        if (!isSplit) println("[SIGN] Signing APK via apksigner...")
        val signArgs = mutableListOf(
            ctx.apksignerBin!!.absolutePath,
            "sign",
            "--ks", ctx.keystoreFile.absolutePath,
            "--ks-type", DEV_KEYSTORE_TYPE,
            "--ks-pass", "pass:$DEV_KEYSTORE_PASSWORD",
        )
        if (ctx.supports16k) signArgs.add("--alignment-preserved")
        signArgs.add(outputApk.absolutePath)
        val signErr = if (isSplit) "apksigner failed for split $splitLabel" else "apksigner failed"
        runProcessChecked(signArgs, signErr)
    } else {
        if (!isSplit) println("\n[WARN] Android SDK zipalign/apksigner not found; falling back to ApkUtils.signApk...")
        val ksDetails = ApkUtils.KeyStoreDetails(
            keyStore = ctx.keystoreFile,
            alias = DEV_KEYSTORE_ALIAS,
            password = DEV_KEYSTORE_PASSWORD,
        )
        ApkUtils.signApk(
            inputApkFile = inputApk,
            outputApkFile = outputApk,
            signer = DEV_KEYSTORE_SIGNER,
            keyStoreDetails = ksDetails,
        )
    }

    if (isSplit) {
        println("[DONE] Signed companion split saved at: ${outputApk.absolutePath}")
    } else if (ctx.canUseSdkTools) {
        println("[DONE] Patched, aligned & signed APK saved at: ${outputApk.absolutePath}")
    } else {
        println("[DONE] Patched & signed APK saved at: ${outputApk.absolutePath}")
    }
}

private fun overrideApkManifestVersionCode(apkFile: File, targetDescription: String): Boolean {
    val uri = java.net.URI.create("jar:" + apkFile.toURI())
    var updated = false
    java.nio.file.FileSystems.newFileSystem(uri, mapOf("create" to "false")).use { fs ->
        val targetManifest = fs.getPath("AndroidManifest.xml")
        if (java.nio.file.Files.exists(targetManifest)) {
            val patchedBytes = setBinaryXmlVersionCode(java.nio.file.Files.readAllBytes(targetManifest), Int.MAX_VALUE)
            java.nio.file.Files.write(targetManifest, patchedBytes)
            updated = true
            println("[PACK] Overrode $targetDescription versionCode -> 2147483647 (Int.MAX_VALUE)")
        }
    }
    return updated
}

private fun syncPatchedManifest(unsignedApk: File, patcherResult: PatcherResult, maxVersionCode: Boolean): Boolean {
    val resApk = patcherResult.resources.resourcesApk ?: return false
    var synced = false
    java.util.zip.ZipFile(resApk).use { resZip ->
        val manifestEntry = resZip.getEntry("AndroidManifest.xml") ?: return false
        val rawManifestBytes = resZip.getInputStream(manifestEntry).readBytes()
        // Apply the versionCode override in the same pass so the APK zip is rewritten only once.
        val manifestBytes = if (maxVersionCode) setBinaryXmlVersionCode(rawManifestBytes, Int.MAX_VALUE) else rawManifestBytes
        val uri = java.net.URI.create("jar:" + unsignedApk.toURI())
        java.nio.file.FileSystems.newFileSystem(uri, mapOf("create" to "false")).use { fs ->
            java.nio.file.Files.write(fs.getPath("AndroidManifest.xml"), manifestBytes)
        }
        synced = true
        println("[PACK] Synchronized patched AndroidManifest.xml from resources.apk (${manifestBytes.size} bytes)")
        if (maxVersionCode) println("[PACK] Overrode AndroidManifest.xml versionCode -> 2147483647 (Int.MAX_VALUE)")
    }
    return synced
}

private fun signCompanionSplits(
    containerFile: File,
    targetApp: TargetApp,
    outFile: File,
    tempDir: File,
    maxVersionCode: Boolean,
    signingCtx: SigningContext,
) {
    if (!isSplitContainerName(containerFile.name) || targetApp.splitMergeMode == SplitMergeMode.FULL_BUNDLE) return
    java.util.zip.ZipFile(containerFile).use { apkmZip ->
        val baseEntry = resolveBaseApkEntry(apkmZip, targetApp.packageName)
        val splitApkEntries = apkmZip.entries().asSequence()
            .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) && it.name != baseEntry?.name }
            .toList()
        val safeSplitEntries = splitApkEntries.map { splitEntry ->
            val safeSplitName = safeZipEntryName(splitEntry.name)
                ?: error("Potential path traversal detected in split entry name: ${splitEntry.name}")
            splitEntry to safeSplitName.substringAfterLast('/')
        }
        val seenBasenames = mutableSetOf<String>()
        for ((splitEntry, splitBasename) in safeSplitEntries) {
            if (!seenBasenames.add(splitBasename)) {
                error("Duplicate split basename '$splitBasename' from entry: ${splitEntry.name}")
            }
        }
        safeSplitEntries.parallelStream().forEach { (splitEntry, splitBasename) ->
            val rawSplitFile = File(tempDir, splitBasename)
            if (!rawSplitFile.canonicalPath.startsWith(tempDir.canonicalPath + File.separator)) {
                error("Potential path traversal detected in split entry name: ${splitEntry.name}")
            }
            apkmZip.getInputStream(splitEntry).use { input ->
                rawSplitFile.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            if (maxVersionCode) {
                try {
                    overrideApkManifestVersionCode(rawSplitFile, "companion split ${splitEntry.name}")
                } catch (e: Exception) {
                    println("[WARN] Could not override split ${splitEntry.name} versionCode: ${e.message}")
                }
            }
            // Prefix splits with the output name so bundles of different apps never overwrite
            // each other and `adb install-multiple -r <out-stem>*.apk` installs the whole set.
            val signedSplitFile = File(outFile.parentFile, "${outFile.nameWithoutExtension}.$splitBasename")
            val outParent = outFile.parentFile
            if (outParent == null || !signedSplitFile.canonicalPath.startsWith(outParent.canonicalPath + File.separator)) {
                error("Potential path traversal detected in split entry name: ${splitEntry.name}")
            }
            println("[SIGN] Signing companion split -> ${signedSplitFile.name}...")
            alignAndSignApk(rawSplitFile, signedSplitFile, signingCtx, splitEntry.name)
        }
    }
}

private fun normalizeOutputApkFile(outPath: String): File {
    val resolved = resolveOutputPath(outPath)
    if (resolved.name.endsWith(".apk", ignoreCase = true)) return resolved
    val normalized = File("${resolved.path}.apk")
    println("[PACK] Output path missing .apk extension; normalized to: ${normalized.name}")
    return normalized
}

private fun packageOutputApk(
    outPath: String,
    actualApkFile: File,
    patcherResult: PatcherResult,
    tempDir: File,
    targetApp: TargetApp,
    effectiveApkFile: File,
    dexDigestOption: String?,
) {
    val outFile = normalizeOutputApkFile(outPath)
    outFile.parentFile?.mkdirs()
    val unsignedApk = File(tempDir, "unsigned-work.apk")
    actualApkFile.copyTo(unsignedApk, overwrite = true)
    println("\n[PACK] Applying patcher result to APK (source: ${unsignedApk.length()} bytes)...")
    val maxVersionCode = System.getProperty("maxVersionCode") == "true" || System.getenv("MAX_VERSION_CODE") == "true"
    patcherResult.applyTo(unsignedApk)
    val manifestSynced = syncPatchedManifest(unsignedApk, patcherResult, maxVersionCode)
    if (maxVersionCode && !manifestSynced) {
        overrideApkManifestVersionCode(unsignedApk, "AndroidManifest.xml")
    }
    println("[PACK] After applyTo: unsignedApk exists=${unsignedApk.exists()}, size=${unsignedApk.length()} bytes")
    dexDigestOption?.let { printDexDigest(unsignedApk, it) }

    val signingCtx = buildSigningContext()
    try {
        alignAndSignApk(unsignedApk, outFile, signingCtx)
    } finally {
        unsignedApk.delete()
    }
    signCompanionSplits(effectiveApkFile, targetApp, outFile, tempDir, maxVersionCode, signingCtx)
}

private fun runPatchesAndCollectSummary(
    patcher: Patcher,
    pendingSmaliErrors: MutableList<String>,
    pendingSkipLines: MutableList<String>,
    smaliCompileErrors: MutableList<String>,
    skipWarnings: MutableList<String>,
): PatchRunSummary {
    var totalPatches = 0
    var successfulPatches = 0
    var failedPatches = 0
    val failures = mutableListOf<String>()
    val patchTimings = mutableListOf<Pair<String, Long>>()
    var lastResultNanos = System.nanoTime()

    runBlocking {
        patcher().collect { result ->
            totalPatches++
            val patchName = result.patch.name ?: "Unknown"
            val now = System.nanoTime()
            // The patcher runs patches sequentially and emits one result per patch,
            // so the gap between results is that patch's execution time (the first entry also includes pipeline startup,
            // and an entry also includes any dependency patch that runs for the first time right before it).
            patchTimings.add(patchName to ((now - lastResultNanos) / 1_000_000))
            lastResultNanos = now
            if (pendingSmaliErrors.isNotEmpty()) {
                pendingSmaliErrors.forEach { smaliCompileErrors.add("$patchName: $it") }
                pendingSmaliErrors.clear()
            }
            if (result.exception == null) {
                successfulPatches++
                println("[PASS] $patchName")
                if (pendingSkipLines.isNotEmpty()) {
                    println("[WARN] $patchName passed with skipped steps:")
                    val snapshot = pendingSkipLines.toList()
                    snapshot.forEach { println("    $it") }
                    val suffix = if (snapshot.size > 1) " (+${snapshot.size - 1} more)" else ""
                    skipWarnings.add("$patchName: ${snapshot.first()}$suffix")
                }
            } else {
                failedPatches++
                val err = result.exception?.message ?: "Unknown error"
                println("[FAIL] $patchName -> $err")
                result.exception?.printStackTrace()
                failures.add("$patchName: $err")
            }
            pendingSkipLines.clear()
        }
    }
    return PatchRunSummary(totalPatches, successfulPatches, failedPatches, failures, patchTimings)
}

private fun assertCleanExecution(
    targetApp: TargetApp,
    fingerprintErrors: List<String>,
    smaliCompileErrors: List<String>,
    malformedDexHeaders: List<String>,
    failures: List<String>,
) {
    if (fingerprintErrors.isNotEmpty()) {
        println("\n[ERROR] Unresolved fingerprint mismatches detected during patch execution (${fingerprintErrors.size}):")
        fingerprintErrors.forEach { println("  • $it") }
        error("Patcher execution failed: ${fingerprintErrors.size} fingerprint mismatch(es) detected! A patch update or creation is NEVER complete until 100% of fingerprints resolve cleanly.")
    }
    if (smaliCompileErrors.isNotEmpty()) {
        println("\n[ERROR] Inline smali compile errors detected; the offending instructions were dropped (${smaliCompileErrors.size}):")
        smaliCompileErrors.forEach { println("  • $it") }
        error("Patcher execution failed: ${smaliCompileErrors.size} inline smali compile error(s) detected! Non-range invokes cannot address registers above v15; use the /range form or move values into low registers.")
    }
    if (malformedDexHeaders.isNotEmpty()) {
        println("\n[ERROR] Malformed DEX headers detected (${malformedDexHeaders.size}):")
        malformedDexHeaders.forEach { println("  - $it") }
        error("Patcher execution failed: ${malformedDexHeaders.size} malformed DEX header(s). ART rejects a DEX with zero class_defs and a non-zero class_defs_off; a patch probably mutated every class of an original DEX (call mutableClassDefBy only on classes that need edits).")
    }
    if (failures.isNotEmpty()) {
        println("\nFailure details:")
        failures.forEach { println("  - $it") }
        error("Patcher finished with ${failures.size} failure(s)")
    }
    println("\n100% OF ${targetApp.appName.uppercase()} PATCHES APPLIED WITH ZERO ERRORS AND ZERO FINGERPRINT MISMATCHES!")
}

fun main(args: Array<String>) {
    val userHome = System.getProperty("user.home") ?: "."
    val searchDirs = getSearchDirectories(userHome)
    val (targetApp, apkFile) = resolveTargetAndApk(args, searchDirs)
    require(apkFile.exists()) { "Target APK not found at: ${apkFile.absolutePath}" }

    val patchBundle = resolvePatchBundle()
    val targetPatches = selectTargetPatches(patchBundle, targetApp, System.getProperty("patchName")?.trim())
    forceBooleanPatchOptions(targetPatches)
    applyStringPatchOptions(targetPatches)

    println("Loaded ${targetPatches.size} patch(es) for ${targetApp.appName} from ${patchBundle.name}:")
    targetPatches.sortedBy { it.name }.forEach { println("  • ${it.name}") }

    val tempDir = File(PATCHER_WORKSPACE_DIR).absoluteFile
    tempDir.deleteRecursively()
    tempDir.mkdirs()

    val actualApkFile = prepareWorkspaceApk(apkFile, targetApp)
    val config = PatcherConfig(
        apkFile = actualApkFile,
        temporaryFilesPath = tempDir,
        keepArchitectures = setOf(CpuArchitecture.ARM64_V8A, CpuArchitecture.ARMEABI_V7A),
        useBytecodeMode = BytecodeMode.STRIP_FAST,
        verifier = NoOpDexVerifier,
    )

    println("\n[INIT] Initializing Morphe Patcher engine...")
    val patcher = Patcher(config)
    verifyInputVersion(patcher, targetPatches, targetApp, apkFile)
    verifyInputDigest(patcher, targetApp, apkFile)
    patcher += targetPatches

    println("[EXEC] Executing patch pipeline on ${apkFile.name} (target: ${targetApp.appName})...")
    val originalOut = System.out
    val originalErr = System.err
    val fingerprintErrors = java.util.concurrent.CopyOnWriteArrayList<String>()
    val pendingSmaliErrors = java.util.concurrent.CopyOnWriteArrayList<String>()
    val pendingSkipLines = java.util.concurrent.CopyOnWriteArrayList<String>()
    val smaliCompileErrors = mutableListOf<String>()
    val malformedDexHeaders = mutableListOf<String>()
    val skipWarnings = mutableListOf<String>()

    System.setOut(PrintStream(InterceptingOutputStream(originalOut, pendingSmaliErrors, fingerprintErrors, pendingSkipLines), true, "UTF-8"))
    System.setErr(PrintStream(InterceptingOutputStream(originalErr, pendingSmaliErrors, fingerprintErrors, pendingSkipLines), true, "UTF-8"))

    val summary: PatchRunSummary
    try {
        summary = runPatchesAndCollectSummary(patcher, pendingSmaliErrors, pendingSkipLines, smaliCompileErrors, skipWarnings)

        println("\n========================================")
        println("FINAL PATCHING RESULT")
        println("========================================")
        println("Target App:    ${targetApp.appName} (${targetApp.packageName})")
        println("APK File:      ${apkFile.name}")
        println("Total patches: ${summary.totalPatches}")
        println("Successful:    ${summary.successfulPatches}")
        println("Failed:        ${summary.failedPatches}")
        println("Detected Fingerprint Failures: ${fingerprintErrors.size}")
        println("Detected Smali Compile Errors: ${smaliCompileErrors.size}")
        println("Patches with skipped steps: ${skipWarnings.size}")
        skipWarnings.forEach { println("  - $it") }
        printPatchTimings(summary.patchTimings, resolveSlowPatchThreshold(), summary.patchTimings.firstOrNull()?.first)

        if (summary.failedPatches == 0 && fingerprintErrors.isEmpty() && smaliCompileErrors.isEmpty()) {
            println("\n[BUILD] Compiling modified bytecode & assets via patcher.get()...")
            File(tempDir, "patched/dex").mkdirs()
            File(tempDir, "patched/originalDex").mkdirs()
            val patcherResult = patcher.get()
            println("[BUILD] Compiled ${patcherResult.dexFiles.size} DEX files successfully.")
            verifyDexHeaders(File(tempDir, "patched"), malformedDexHeaders)

            val outPath = System.getProperty("outputApk")
            val dexDigestOption = resolveDexDigestOption()
            if (outPath != null) {
                packageOutputApk(outPath, actualApkFile, patcherResult, tempDir, targetApp, apkFile, dexDigestOption)
            } else if (dexDigestOption != null) {
                // Without -Pout an unsigned work APK is still assembled so the digest covers exactly what -Pout would ship.
                val digestApk = File(tempDir, "digest-work.apk")
                actualApkFile.copyTo(digestApk, overwrite = true)
                patcherResult.applyTo(digestApk)
                printDexDigest(digestApk, dexDigestOption)
                digestApk.delete()
            }
        }
    } finally {
        System.setOut(originalOut)
        System.setErr(originalErr)
        patcher.close()
        tempDir.deleteRecursively()
        File(APKM_SOURCE_DIR).deleteRecursively()
    }

    assertCleanExecution(targetApp, fingerprintErrors, smaliCompileErrors, malformedDexHeaders, summary.failures)
}

private fun resolveSlowPatchThreshold(): Double {
    val raw = System.getProperty("slowPatchSeconds") ?: return DEFAULT_SLOW_PATCH_SECONDS
    val parsed = raw.toDoubleOrNull()
    if (parsed == null || parsed <= 0.0) {
        println("[WARN] Invalid slowPatchSeconds '$raw'; using default $DEFAULT_SLOW_PATCH_SECONDS s.")
        return DEFAULT_SLOW_PATCH_SECONDS
    }
    return parsed
}

private fun printPatchTimings(
    timings: List<Pair<String, Long>>,
    thresholdSeconds: Double,
    firstPatchName: String? = timings.firstOrNull()?.first,
) {
    if (timings.isEmpty()) return

    val sorted = timings.sortedByDescending { it.second }
    println("Slowest patches:")
    for ((name, elapsedMs) in sorted.take(5)) {
        val seconds = elapsedMs / 1000.0
        val formatted = String.format(java.util.Locale.ROOT, "%.1f", seconds)
        val startupNote = if (name == firstPatchName) " (includes pipeline startup)" else ""
        println("  $formatted s  $name$startupNote")
    }

    val totalSeconds = timings.sumOf { it.second } / 1000.0
    val formattedTotal = String.format(java.util.Locale.ROOT, "%.1f", totalSeconds)
    println("Total patch time: $formattedTotal s")

    val formattedThreshold = String.format(java.util.Locale.ROOT, "%.1f", thresholdSeconds)
    for ((name, elapsedMs) in sorted) {
        val seconds = elapsedMs / 1000.0
        if (seconds > thresholdSeconds) {
            val formattedSeconds = String.format(java.util.Locale.ROOT, "%.1f", seconds)
            val startupNote = if (name == firstPatchName) " (includes pipeline startup)" else ""
            println("[WARN] Slow patch: $name took $formattedSeconds s (threshold $formattedThreshold s)$startupNote")
        }
    }
}

private fun resolveOutputPath(path: String): File {
    val directFile = File(path)
    if (directFile.isAbsolute) return directFile
    val fromParent = File("..", path)
    return if (fromParent.parentFile?.isDirectory == true) {
        fromParent.canonicalFile
    } else {
        directFile.absoluteFile
    }
}

private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
}

private fun sha256FileHex(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(8192)
    file.inputStream().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            md.update(buffer, 0, read)
        }
    }
    return md.digest().joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
}

private fun writeDexDigestFile(file: File, content: String) {
    file.parentFile?.mkdirs()
    file.writeText(content, Charsets.UTF_8)
    println("[DIGEST] Per-file digests written to ${file.absolutePath}")
}

private fun resolveDexDigestOption(): String? {
    val raw = System.getProperty("dexDigest") ?: return null
    if (raw.isBlank()) {
        println("[WARN] -PdexDigest has no value; use true or a file path. Digest skipped.")
        return null
    }
    if (raw.equals("false", ignoreCase = true)) return null
    return raw
}

private fun printDexDigest(apk: File, option: String) {
    val dexPattern = Regex("""^classes\d*\.dex$""")
    val fileDigests = java.util.zip.ZipFile(apk).use { zip ->
        zip.entries().asSequence()
            .filter { !it.isDirectory && dexPattern.matches(it.name) }
            .map { entry ->
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                entry.name to sha256Hex(bytes)
            }
            .toList()
    }

    val linesText = fileDigests
        .sortedBy { it.first }
        .joinToString("") { "${it.first} ${it.second}\n" }
    val aggregate = sha256Hex(linesText.toByteArray(Charsets.UTF_8))
    println("[DIGEST] Patched DEX set SHA-256: $aggregate (${fileDigests.size} files)")

    if (!option.equals("true", ignoreCase = true)) {
        writeDexDigestFile(resolveOutputPath(option), linesText)
    }
}

// DEX header layout constants defined by the Dalvik Executable (DEX) format specification.
private const val DEX_HEADER_MIN_SIZE = 0x70
private const val DEX_HEADER_CLASS_DEFS_SIZE_OFFSET = 0x60
private const val DEX_HEADER_CLASS_DEFS_OFF_OFFSET = 0x64

private fun isMalformedDexHeader(classDefsSize: Long, classDefsOff: Long): Boolean {
    return classDefsSize == 0L && classDefsOff != 0L
}

private fun readDexHeader(file: File): ByteArray? {
    if (file.length() < DEX_HEADER_MIN_SIZE) return null
    val header = ByteArray(DEX_HEADER_MIN_SIZE)
    val readCount = file.inputStream().use { it.readNBytes(header, 0, DEX_HEADER_MIN_SIZE) }
    if (readCount < DEX_HEADER_MIN_SIZE) return null
    return header
}

private fun checkDexHeader(file: File, root: File): String? {
    val relPath = file.relativeTo(root).invariantSeparatorsPath
    val header = readDexHeader(file)
        ?: return "$relPath (file size ${file.length()} < 0x70 bytes)"
    val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
    val classDefsSize = buffer.getInt(DEX_HEADER_CLASS_DEFS_SIZE_OFFSET).toLong() and 0xFFFF_FFFFL
    val classDefsOff = buffer.getInt(DEX_HEADER_CLASS_DEFS_OFF_OFFSET).toLong() and 0xFFFF_FFFFL
    if (isMalformedDexHeader(classDefsSize, classDefsOff)) {
        return "$relPath (class_defs_size=$classDefsSize, class_defs_off=$classDefsOff)"
    }
    return null
}

// Raw assets under other/ are excluded because ART never loads them as app DEX.
private fun findDexFiles(root: File): List<File> {
    if (!root.isDirectory) return emptyList()
    val pattern = Regex("""^classes\d*\.dex$""", RegexOption.IGNORE_CASE)
    return listOf(File(root, "dex"), File(root, "originalDex"))
        .mapNotNull { it.listFiles() }
        .flatMap { it.toList() }
        .filter { it.isFile && pattern.matches(it.name) }
        .sortedBy { it.path }
}

private fun findMalformedDexHeaders(root: File, dexFiles: List<File> = findDexFiles(root)): List<String> {
    return dexFiles.mapNotNull { checkDexHeader(it, root) }
}

private fun verifyDexHeaders(patchedDir: File, malformedDexHeaders: MutableList<String>) {
    val dexFiles = findDexFiles(patchedDir)
    if (dexFiles.isEmpty()) {
        println("[WARN] DEX header check skipped: no DEX files found under patched/.")
        return
    }
    val malformed = findMalformedDexHeaders(patchedDir, dexFiles)
    println("[BUILD] DEX header check: ${dexFiles.size} file(s) inspected, ${malformed.size} malformed.")
    if (malformed.isNotEmpty()) {
        malformed.forEach { println("  - $it") }
        malformedDexHeaders.addAll(malformed)
    }
}

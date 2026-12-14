package app.offlinetranslator.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import java.io.File

enum class DeviceTier(val badgeSk: String, val titleSk: String) {
    FLAGSHIP("🏆 Vlajková loď", "Najvyšší výkon"),
    BALANCED("⚡ Stredná trieda", "Bežný výkonný telefón"),
    LITE("🪶 Úsporný režim", "Starší / nenáročný telefón"),
}

data class DeviceBenchmarkReport(
    val tier: DeviceTier,
    val totalRamGb: Double,
    val freeStorageGb: Double,
    val cpuCores: Int,
    val maxCpuMhz: Int,
    val socName: String,
    val hasArmDotProd: Boolean,
    val hasArmI8mm: Boolean,
    val perfScore: Int, // 0..100 composite hardware score
    val recommendedModel: RecommendedGguf,
    val summarySk: String,
    val reasonSk: String,
) {
    fun summaryFor(uiLang: String): String {
        if (uiLang == "sk") return summarySk
        val tierLabel = when (tier) {
            DeviceTier.FLAGSHIP -> "🏆 Flagship"
            DeviceTier.BALANCED -> "⚡ Mid-range"
            DeviceTier.LITE -> "🪶 Lightweight"
        }
        val freq = if (maxCpuMhz > 0) " • max %.2f GHz".format(maxCpuMhz / 1000.0) else ""
        val simd = when {
            hasArmI8mm -> " • ARMv9 i8mm ✓"
            hasArmDotProd -> " • NEON dotprod ✓"
            else -> ""
        }
        return "$tierLabel (score $perfScore/100) • %.1f GB RAM • %d cores%s%s • %s".format(
            totalRamGb, cpuCores, freq, simd, socName
        )
    }

    fun reasonFor(uiLang: String): String {
        if (uiLang == "sk") return reasonSk
        return when {
            recommendedModel.profile == "litert_translategemma" ->
                "Dedicated Google TranslateGemma 4B on LiteRT GPU (%s, %.1f GB RAM) → %s (55-language specialist + GPU acceleration).".format(
                    socName, totalRamGb, recommendedModel.title
                )
            recommendedModel.profile == "litert_hymt3" ->
                "Dedicated 102-language translator on LiteRT GPU (%s, %.1f GB RAM) → %s (lossless int8 quality + 14–27 tok/s GPU speed).".format(
                    socName, totalRamGb, recommendedModel.title
                )
            recommendedModel.profile == "litert_npu" ->
                "Google %s NPU detected (%.1f GB RAM) → %s (hardware EdgeTPU NPU via LiteRT-LM).".format(
                    socName, totalRamGb, recommendedModel.title
                )
            recommendedModel.profile == "litert_gpu" ->
                "LiteRT GPU ready (%s, %.1f GB RAM) → %s (LiteRT GPU ML Drift acceleration).".format(
                    socName, totalRamGb, recommendedModel.title
                )
            tier == DeviceTier.FLAGSHIP ->
                "High RAM (%.1f GB) + flagship SoC (%s) → %s.".format(totalRamGb, socName, recommendedModel.title)
            tier == DeviceTier.BALANCED ->
                "Balanced hardware (%.1f GB RAM, %s) → %s.".format(totalRamGb, socName, recommendedModel.title)
            else ->
                "Lower RAM (%.1f GB) or free space (%.1f GB) → selected lightweight model for smooth offline use.".format(totalRamGb, freeStorageGb)
        }
    }
}

/**
 * Evaluates actual Android hardware capabilities at startup (RAM, CPU max frequency,
 * ARMv8/v9 SIMD extensions like dotprod/i8mm, free storage, and a fast CPU micro-benchmark)
 * to automatically pick the optimal offline translation model tier.
 */
object DeviceProfiler {

    fun evaluate(context: Context, modelsDir: File): DeviceBenchmarkReport {
        val totalRamBytes = readTotalRamBytes(context)
        val freeStorageBytes = readFreeStorageBytes(modelsDir)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val maxMhz = readPeakCpuMhz(cores)
        val cpuFeatures = readCpuFeatures()
        val hasDotProd = "asimddp" in cpuFeatures
        val hasI8mm = "i8mm" in cpuFeatures
        val is64Bit = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        val socName = readSocLabel()

        // Fast ~15ms deterministic compute benchmark (matrix-like MAC loop)
        val computeScore = runQuickComputeScore()

        val ramGb = totalRamBytes / (1024.0 * 1024.0 * 1024.0)
        val freeGb = freeStorageBytes / (1024.0 * 1024.0 * 1024.0)

        // Composite hardware score (0..100)
        var score = 0
        score += when {
            ramGb >= 14.0 -> 40
            ramGb >= 11.0 -> 34
            ramGb >= 7.0 -> 24
            ramGb >= 5.0 -> 14
            else -> 6
        }
        score += when {
            maxMhz >= 3200 -> 25
            maxMhz >= 2700 -> 20
            maxMhz >= 2200 -> 14
            maxMhz > 0 -> 8
            else -> 14 // unknown sysfs permission on some devices -> neutral
        }
        if (hasI8mm) score += 12
        if (hasDotProd) score += 8
        if (cores >= 8) score += 5
        score += (computeScore.coerceIn(0, 10))
        score = score.coerceIn(5, 100)

        val (tier, reason) = when {
            !is64Bit || ramGb < 5.2 || freeGb < 3.5 -> {
                val why = when {
                    freeGb < 3.5 -> "Málo voľného úložiska (%.1f GB) → zvolený ľahký model.".format(freeGb)
                    ramGb < 5.2 -> "Nižšia RAM (%.1f GB) → zvolený nenáročný model bez rizika pádu.".format(ramGb)
                    else -> "Starší 32-bit procesor → zvolený úsporný model."
                }
                DeviceTier.LITE to why
            }
            ramGb >= 11.0 && freeGb >= 4.5 && (score >= 68 || maxMhz >= 2900 || hasI8mm) -> {
                DeviceTier.FLAGSHIP to
                    "Vysoká RAM (%.1f GB) + výkonný SoC (%s) → TranslateGemma 4B i1-Q6_K (6-bit imatrix, bleskový a stabilný bez OOM).".format(ramGb, socName)
            }
            ramGb >= 6.8 && freeGb >= 3.5 && score >= 36 -> {
                DeviceTier.BALANCED to
                    "Vyvážený hardvér (%.1f GB RAM, %s) → TranslateGemma 4B i1-Q4_K_M (rýchly a šetrný k RAM).".format(ramGb, socName)
            }
            else -> {
                DeviceTier.LITE to
                    "Starší / úspornejší hardvér (%.1f GB RAM) → zvolený rýchly nenáročný model.".format(ramGb)
            }
        }

        val deviceModel = Build.MODEL.orEmpty()
        val model = LanguageCatalog.modelForTier(tier, socName, deviceModel, ramGb)
        val finalReason = when (model.profile) {
            "litert_translategemma" ->
                "Dedikovaný Google TranslateGemma 4B na LiteRT GPU (%s, %.1f GB RAM) → %s (55-jazykový špecialista + GPU akcelerácia).".format(
                    socName, ramGb, model.title
                )
            "litert_hymt3" ->
                "Dedikovaný 102-jazykový prekladač s LiteRT GPU (%s, %.1f GB RAM) → %s (plná int8 kvalita + 14–27 tok/s na GPU; pre max. 55-jazykovú presnosť si môžete kedykoľvek zvoliť TranslateGemma 4B).".format(
                    socName, ramGb, model.title
                )
            "litert_npu" ->
                "Detegovaný Google %s NPU (%.1f GB RAM) → %s (hardvérový EdgeTPU NPU cez LiteRT-LM).".format(
                    socName, ramGb, model.title
                )
            "litert_gpu" ->
                "Detegovaný Google Pixel (%s, %.1f GB RAM) → %s (GPU akcelerácia cez LiteRT-LM ML Drift).".format(
                    socName, ramGb, model.title
                )
            else -> reason
        }
        val freqPart = if (maxMhz > 0) " • max %.2f GHz".format(maxMhz / 1000.0) else ""
        val simdPart = when {
            model.profile == "litert_translategemma" -> " • LiteRT GPU ✓"
            model.profile == "litert_hymt3" -> " • LiteRT GPU int8 ✓"
            model.profile == "litert_npu" -> " • Tensor NPU ✓"
            model.profile == "litert_gpu" -> " • LiteRT GPU ✓"
            hasI8mm -> " • ARMv9 i8mm ✓"
            hasDotProd -> " • NEON dotprod ✓"
            else -> ""
        }
        val summary = "${tier.badgeSk} (skóre $score/100) • %.1f GB RAM • %d jadier%s%s • %s".format(
            ramGb, cores, freqPart, simdPart, socName
        )

        return DeviceBenchmarkReport(
            tier = tier,
            totalRamGb = ramGb,
            freeStorageGb = freeGb,
            cpuCores = cores,
            maxCpuMhz = maxMhz,
            socName = socName,
            hasArmDotProd = hasDotProd,
            hasArmI8mm = hasI8mm,
            perfScore = score,
            recommendedModel = model,
            summarySk = summary,
            reasonSk = finalReason,
        )
    }

    private fun readTotalRamBytes(context: Context): Long = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        mi.totalMem
    } catch (_: Throwable) {
        8_000_000_000L
    }

    private fun readFreeStorageBytes(dir: File): Long = try {
        StatFs(dir.absolutePath).availableBytes
    } catch (_: Throwable) {
        32_000_000_000L
    }

    private fun readPeakCpuMhz(cores: Int): Int {
        var maxKhz = 0
        for (i in 0 until cores.coerceAtMost(16)) {
            val f = File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            try {
                if (f.canRead()) {
                    val khz = f.readText().trim().toIntOrNull() ?: 0
                    if (khz > maxKhz) maxKhz = khz
                }
            } catch (_: Throwable) {
            }
        }
        return maxKhz / 1000
    }

    private fun readCpuFeatures(): Set<String> {
        return try {
            val txt = File("/proc/cpuinfo").readText().lowercase()
            val line = txt.lineSequence().firstOrNull { it.startsWith("features") } ?: return emptySet()
            line.substringAfter(":").trim().split(Regex("\\s+")).toSet()
        } catch (_: Throwable) {
            emptySet()
        }
    }

    private fun readSocLabel(): String {
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { !it.isNullOrBlank() && it != "unknown" }
        } else null
        return soc ?: Build.MODEL ?: Build.HARDWARE ?: "Android SoC"
    }

    /**
     * Quick ~10–25ms CPU throughput probe (returns 0..10 score).
     */
    private fun runQuickComputeScore(): Int {
        val n = 256
        val a = FloatArray(n) { (it % 17) * 0.13f }
        val b = FloatArray(n) { (it % 13) * 0.19f }
        val t0 = System.nanoTime()
        var acc = 0f
        for (rep in 0 until 2000) {
            var s = 0f
            for (i in 0 until n) {
                s += a[i] * b[i]
            }
            acc += s
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
        if (acc == -123456f) return 0 // prevent dead-code elimination
        return when {
            elapsedMs < 3.0 -> 10
            elapsedMs < 6.0 -> 8
            elapsedMs < 12.0 -> 6
            elapsedMs < 25.0 -> 4
            else -> 2
        }
    }
}

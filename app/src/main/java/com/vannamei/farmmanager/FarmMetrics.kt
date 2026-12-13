package com.vannamei.farmmanager

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Derived production indicators for one culture cycle.
 * Mortality is treated as cumulative only when the operator records cumulative counts.
 */
data class CycleMetrics(
    val feedKg: Double,
    val costRp: Double,
    val harvestKg: Double,
    val mortalityCount: Long,
    val lastMbwGram: Double?,
    val estimatedPopulation: Long?,
    val estimatedBiomassKg: Double?,
    val survivalRatePercent: Double?,
    val fcr: Double?,
    val costPerHarvestKg: Double?,
    val adgGramPerDay: Double?
)

fun calculateCycleMetrics(cycle: Cycle, logs: List<FarmLog>): CycleMetrics {
    val feed = logs.filter { it.type == "Pakan" }.sumOf { it.value }
    val cost = logs.filter { it.type.startsWith("Biaya") }.sumOf { it.value }
    val harvest = logs.filter { it.type.startsWith("Panen") }.sumOf { it.value }
    val mortality = logs.filter { it.type == "Mortalitas" }.sumOf { it.value }.toLong()
    val samples = logs.filter { it.type == "Sampling" && it.value > 0.0 }
        .sortedBy { runCatching { LocalDate.parse(it.date) }.getOrNull() ?: LocalDate.MIN }
    val last = samples.lastOrNull()
    val population = (cycle.seed - mortality).coerceAtLeast(0L)
    val biomass = last?.let { it.value * population / 1000.0 }
    val adg = if (samples.size >= 2) {
        val first = samples[samples.lastIndex - 1]
        val days = runCatching {
            ChronoUnit.DAYS.between(LocalDate.parse(first.date), LocalDate.parse(last!!.date))
        }.getOrDefault(0L)
        if (days > 0) (last!!.value - first.value) / days else null
    } else null

    return CycleMetrics(
        feedKg = feed,
        costRp = cost,
        harvestKg = harvest,
        mortalityCount = mortality,
        lastMbwGram = last?.value,
        estimatedPopulation = if (cycle.seed > 0) population else null,
        estimatedBiomassKg = biomass,
        survivalRatePercent = if (cycle.seed > 0) population.toDouble() / cycle.seed * 100.0 else null,
        fcr = if (harvest > 0.0) feed / harvest else null,
        costPerHarvestKg = if (harvest > 0.0) cost / harvest else null,
        adgGramPerDay = adg
    )
}

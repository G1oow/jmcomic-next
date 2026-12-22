package com.par9uet.jm.utils

/** 单条更新线路的实测结果；[latencyMs] / [throughputBps] 为 null 表示该项测不通。 */
data class AppUpdateLineProbe(
    val mirror: AppUpdateMirror,
    val latencyMs: Long? = null,
    val throughputBps: Long? = null,
)

/** 按延迟升序排名；测不通的线路不参与排名，由兜底链兜住。 */
fun rankAppUpdateMirrorsByLatency(probes: List<AppUpdateLineProbe>): List<AppUpdateMirror> =
    probes.asSequence()
        .filter { it.latencyMs != null }
        .sortedBy { it.latencyMs ?: Long.MAX_VALUE }
        .map { it.mirror }
        .distinctBy { it.id }
        .toList()

/** 按吞吐降序排名；测不通的线路不参与排名，由兜底链兜住。 */
fun rankAppUpdateMirrorsByThroughput(probes: List<AppUpdateLineProbe>): List<AppUpdateMirror> =
    probes.asSequence()
        .filter { it.throughputBps != null }
        .sortedByDescending { it.throughputBps ?: Long.MIN_VALUE }
        .map { it.mirror }
        .distinctBy { it.id }
        .toList()

package com.par9uet.jm.ui.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.par9uet.jm.network.ComicCoverUrlResolver
import com.par9uet.jm.network.RouteGroup
import com.par9uet.jm.network.RouteLatencyProber
import com.par9uet.jm.network.RouteProbeResult
import com.par9uet.jm.network.routeProbeKey
import com.par9uet.jm.network.selectFastestReachableRoute
import com.par9uet.jm.repository.impl.EmbeddedClientManager
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.store.ToastManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class RouteLatencyUIState(
    val embeddedDomains: List<String> = emptyList(),
    val preferredEmbeddedDomain: String = "",
    val networkApiList: List<String> = emptyList(),
    val selectedNetworkApi: String = "",
    val imageCdnHosts: List<String> = ComicCoverUrlResolver.defaultImageCdnHosts,
    val results: Map<String, RouteProbeResult> = emptyMap(),
    val isTestingAll: Boolean = false,
    val testingGroups: Set<RouteGroup> = emptySet(),
    val isRefreshingDomains: Boolean = false,
)

class RouteLatencyViewModel(
    private val embeddedClientManager: EmbeddedClientManager,
    private val localSettingManager: LocalSettingManager,
    private val routeLatencyProber: RouteLatencyProber,
    private val toastManager: ToastManager,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RouteLatencyUIState())
    val uiState = _uiState.asStateFlow()

    init {
        loadRoutes()
        viewModelScope.launch {
            localSettingManager.localSettingState.collect { setting ->
                _uiState.update { state ->
                    state.copy(
                        networkApiList = setting.apiList,
                        selectedNetworkApi = setting.api,
                    )
                }
            }
        }
    }

    fun loadRoutes() {
        viewModelScope.launch {
            val (domains, preferred) = withContext(Dispatchers.IO) {
                embeddedClientManager.getEmbeddedDomains() to
                    embeddedClientManager.getPreferredDomain().orEmpty()
            }
            val setting = localSettingManager.localSettingState.value
            _uiState.update { state ->
                state.copy(
                    embeddedDomains = domains,
                    preferredEmbeddedDomain = preferred.ifBlank { domains.firstOrNull().orEmpty() },
                    networkApiList = setting.apiList,
                    selectedNetworkApi = setting.api,
                    imageCdnHosts = ComicCoverUrlResolver.defaultImageCdnHosts,
                )
            }
        }
    }

    fun refreshEmbeddedDomains() {
        if (_uiState.value.isRefreshingDomains) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingDomains = true) }
            val (domains, preferred) = withContext(Dispatchers.IO) {
                val refreshed = embeddedClientManager.refreshDomains()
                refreshed to embeddedClientManager.getPreferredDomain().orEmpty()
            }
            _uiState.update { state ->
                state.copy(
                    embeddedDomains = domains,
                    preferredEmbeddedDomain = preferred.ifBlank { domains.firstOrNull().orEmpty() },
                    isRefreshingDomains = false,
                )
            }
            toastManager.showAsync("已更新 ${domains.size} 条内置 API 线路")
        }
    }

    fun testSingle(group: RouteGroup, target: String) {
        viewModelScope.launch {
            probeAndStore(group, target)
        }
    }

    fun testGroup(group: RouteGroup) {
        if (group in _uiState.value.testingGroups) return
        viewModelScope.launch {
            _uiState.update { it.copy(testingGroups = it.testingGroups + group) }
            try {
                val targets = targetsForGroup(group)
                val semaphore = Semaphore(MAX_CONCURRENT_PROBES)
                coroutineScope {
                    targets.map { target ->
                        async {
                            semaphore.withPermit {
                                probeAndStore(group, target)
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                _uiState.update { it.copy(testingGroups = it.testingGroups - group) }
            }
        }
    }

    fun testAll() {
        if (_uiState.value.isTestingAll) return
        viewModelScope.launch {
            val allGroups = setOf(RouteGroup.EMBEDDED_API, RouteGroup.IMAGE_CDN, RouteGroup.NETWORK_API)
            _uiState.update { it.copy(isTestingAll = true, testingGroups = it.testingGroups + allGroups) }
            try {
                val tasks = buildList {
                    targetsForGroup(RouteGroup.EMBEDDED_API).forEach { add(RouteGroup.EMBEDDED_API to it) }
                    targetsForGroup(RouteGroup.IMAGE_CDN).forEach { add(RouteGroup.IMAGE_CDN to it) }
                    targetsForGroup(RouteGroup.NETWORK_API).forEach { add(RouteGroup.NETWORK_API to it) }
                }
                val semaphore = Semaphore(MAX_CONCURRENT_PROBES)
                val outcomes = coroutineScope {
                    tasks.map { (group, target) ->
                        async {
                            semaphore.withPermit {
                                probeAndStore(group, target)
                            }
                        }
                    }.awaitAll()
                }
                val reachableCount = outcomes.count { it.isReachable }
                toastManager.showAsync("测速完成：$reachableCount/${outcomes.size} 条线路可用")
            } finally {
                _uiState.update { it.copy(isTestingAll = false, testingGroups = it.testingGroups - allGroups) }
            }
        }
    }

    fun selectEmbeddedDomain(domain: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                embeddedClientManager.selectPreferredDomain(domain)
            }
            val domains = withContext(Dispatchers.IO) { embeddedClientManager.getEmbeddedDomains() }
            _uiState.update { state ->
                state.copy(
                    embeddedDomains = domains,
                    preferredEmbeddedDomain = domain,
                )
            }
            toastManager.showAsync("已切换内置 API 优先线路：$domain")
        }
    }

    fun selectFastestEmbeddedDomain() {
        val state = _uiState.value
        val fastest = selectFastestReachableRoute(
            candidates = state.embeddedDomains,
            results = state.results,
            group = RouteGroup.EMBEDDED_API,
        )
        if (fastest == null) {
            toastManager.showAsync("暂无可用内置 API 测速结果，请先检测延迟")
            return
        }
        selectEmbeddedDomain(fastest)
    }

    fun selectNetworkApi(baseUrl: String) {
        localSettingManager.updateApi(baseUrl)
        toastManager.showAsync("已切换网络 API：${baseUrl.removePrefix("https://")}")
    }

    private fun targetsForGroup(group: RouteGroup): List<String> = when (group) {
        RouteGroup.EMBEDDED_API -> _uiState.value.embeddedDomains
        RouteGroup.NETWORK_API -> _uiState.value.networkApiList
        RouteGroup.IMAGE_CDN -> _uiState.value.imageCdnHosts
    }

    private suspend fun probeAndStore(group: RouteGroup, target: String): RouteProbeResult {
        val key = routeProbeKey(group, target)
        _uiState.update { state ->
            state.copy(
                results = state.results + (key to RouteProbeResult(isTesting = true))
            )
        }
        val result = routeLatencyProber.probe(group, target)
        _uiState.update { state ->
            state.copy(
                results = state.results + (key to result)
            )
        }
        return result
    }

    private companion object {
        const val MAX_CONCURRENT_PROBES = 4
    }
}

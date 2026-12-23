package com.par9uet.jm.ui.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.par9uet.jm.data.models.TagBlockState
import com.par9uet.jm.data.models.initialTagBlockSelection
import com.par9uet.jm.data.models.toggleTagSelection
import com.par9uet.jm.repository.UserRepository
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.store.ToastManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.models.CommonUIState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TagBlockSubmitAction {
    SAVE,
    CLEAR,
}

class AccountBlockedTagsViewModel(
    private val userRepository: UserRepository,
    private val userManager: UserManager,
    private val toastManager: ToastManager,
) : ViewModel() {

    private val _state = MutableStateFlow(CommonUIState<TagBlockState>(isLoading = true))
    val state = _state.asStateFlow()

    private val _selectedTags = MutableStateFlow<List<String>>(emptyList())
    val selectedTags = _selectedTags.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving = _isSaving.asStateFlow()

    private val _submitError = MutableStateFlow<String?>(null)
    val submitError = _submitError.asStateFlow()

    private val _failedSubmitAction = MutableStateFlow<TagBlockSubmitAction?>(null)
    val failedSubmitAction = _failedSubmitAction.asStateFlow()

    private var loadJob: Job? = null

    fun loadState() {
        val userId = userManager.userState.value.data?.id ?: 0
        if (userId <= 0) {
            loadJob?.cancel()
            _state.value = CommonUIState(isError = true, errorMsg = "请先登录")
            _selectedTags.value = emptyList()
            _submitError.value = null
            _failedSubmitAction.value = null
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, isError = false, errorMsg = null) }
            when (val result = userRepository.getTagBlockState()) {
                is NetWorkResult.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isError = true,
                            errorMsg = result.message,
                        )
                    }
                }

                is NetWorkResult.Success -> {
                    _state.value = CommonUIState(data = result.data)
                    _selectedTags.value = initialTagBlockSelection(result.data)
                    _submitError.value = null
                    _failedSubmitAction.value = null
                }
            }
        }
    }

    fun toggleTag(tag: String) {
        val state = _state.value.data ?: return
        if (!state.canEdit || _isSaving.value) return
        _selectedTags.update { current -> toggleTagSelection(current, tag) }
        _submitError.value = null
        _failedSubmitAction.value = null
    }

    fun saveSelectedTags() {
        submit(
            tags = _selectedTags.value,
            successMessage = "账号屏蔽标签已保存",
            action = TagBlockSubmitAction.SAVE,
        )
    }

    fun clearBlockedTags() {
        submit(
            tags = emptyList(),
            successMessage = "账号屏蔽标签已清空",
            action = TagBlockSubmitAction.CLEAR,
        )
    }

    private fun submit(
        tags: List<String>,
        successMessage: String,
        action: TagBlockSubmitAction,
    ) {
        val state = _state.value.data ?: return
        if (!state.canEdit) {
            toastManager.showAsync("当前账号不可编辑屏蔽标签")
            return
        }
        if (_isSaving.value) return
        val payload = tags.filter { it.isNotBlank() }.distinct()
        loadJob?.cancel()
        _isSaving.value = true
        _submitError.value = null
        _failedSubmitAction.value = null
        viewModelScope.launch {
            try {
                when (val saved = userRepository.saveBlockedTags(payload)) {
                    is NetWorkResult.Error -> {
                        _submitError.value = saved.message
                        _failedSubmitAction.value = action
                        toastManager.showAsync(saved.message)
                    }

                    is NetWorkResult.Success -> {
                        when (val refreshed = userRepository.getTagBlockState()) {
                            is NetWorkResult.Error -> {
                                val message = "$successMessage，但重新读取状态失败：${refreshed.message}"
                                _state.update {
                                    it.copy(
                                        isLoading = false,
                                        isError = true,
                                        errorMsg = message,
                                    )
                                }
                                toastManager.showAsync(message)
                            }

                            is NetWorkResult.Success -> {
                                _state.value = CommonUIState(data = refreshed.data)
                                _selectedTags.value = initialTagBlockSelection(refreshed.data)
                                val message = if (payload.toSet() == refreshed.data.savedTags.toSet()) {
                                    successMessage
                                } else {
                                    "已提交，但服务端返回的屏蔽标签与提交内容不一致，请核对"
                                }
                                toastManager.showAsync(message)
                            }
                        }
                    }
                }
            } finally {
                _isSaving.value = false
            }
        }
    }
}

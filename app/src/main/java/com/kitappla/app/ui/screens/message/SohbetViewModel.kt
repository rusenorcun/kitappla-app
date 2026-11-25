package com.kitappla.app.ui.screens.message

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kitappla.app.core.net.ApiResult
import com.kitappla.app.data.dto.ChatMessageDto
import com.kitappla.app.data.repo.MessageRepository
import com.kitappla.app.data.repo.ReportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SohbetState(
    val conversationId: Long = 0,
    val messages: List<ChatMessageDto> = emptyList(),
    val loading: Boolean = true,
    val sending: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null,
)

@HiltViewModel
class SohbetViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val messageRepository: MessageRepository,
    private val reportRepository: ReportRepository,
) : ViewModel() {

    private val conversationId: Long = savedStateHandle.get<Any>("id")?.toString()?.toLongOrNull() ?: 0L

    private val _state = MutableStateFlow(SohbetState(conversationId = conversationId))
    val state: StateFlow<SohbetState> = _state.asStateFlow()

    init {
        loadMessages()
    }

    fun loadMessages() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            when (val r = messageRepository.messages(conversationId)) {
                is ApiResult.Failure -> _state.value = _state.value.copy(loading = false, error = r.message)
                is ApiResult.Success -> _state.value = _state.value.copy(loading = false, messages = r.value)
            }
        }
    }

    /** [onSent] yalnızca mesaj sunucuya ulaşınca çağrılır; başarısızlıkta yazılan metin kutuda kalır. */
    fun sendMessage(text: String, onSent: () -> Unit = {}) {
        val trimmed = text.trim()
        if (trimmed.isBlank() || _state.value.sending) return

        viewModelScope.launch {
            _state.value = _state.value.copy(sending = true)
            when (val r = messageRepository.sendMessage(conversationId, trimmed)) {
                is ApiResult.Failure -> _state.value = _state.value.copy(sending = false, actionMessage = r.message)
                is ApiResult.Success -> {
                    _state.value = _state.value.copy(
                        sending = false,
                        messages = _state.value.messages + r.value,
                    )
                    onSent()
                }
            }
        }
    }

    fun report(reason: String, note: String?) {
        viewModelScope.launch {
            when (val r = reportRepository.report("CONVERSATION", conversationId, reason, note)) {
                is ApiResult.Failure -> _state.value = _state.value.copy(actionMessage = r.message)
                is ApiResult.Success -> _state.value = _state.value.copy(actionMessage = "Sohbet şikâyet edildi.")
            }
        }
    }

    private var pollJob: Job? = null

    /**
     * Ekran görünürken karşı tarafın yeni mesajlarını sessizce çeker. Uygulamada canlı akış yok; bu olmadan
     * sohbet açıkken gelen mesajlar ekrandan çıkıp girene kadar görünmüyordu.
     */
    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(POLL_MILLIS)
                refreshSilently()
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    private suspend fun refreshSilently() {
        val s = _state.value
        if (s.loading || s.sending) return
        val r = messageRepository.messages(conversationId)
        // Gönderim sürerken gelen eski liste yeni mesajı ekrandan silmesin
        if (r is ApiResult.Success && !_state.value.sending && r.value != _state.value.messages) {
            _state.value = _state.value.copy(messages = r.value, error = null)
        }
    }

    fun clearActionMessage() {
        _state.value = _state.value.copy(actionMessage = null)
    }

    companion object {
        const val POLL_MILLIS = 5_000L
    }
}

package it.davide.mygarage.core.common

import androidx.annotation.StringRes
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

data class AppMessage(@StringRes val text: Int, val args: List<Any> = emptyList())

/** Messaggi brevi mostrati come snackbar dalla radice: sopravvivono alla chiusura della schermata che li manda. */
@Singleton
class AppMessages @Inject constructor() {
    private val channel = Channel<AppMessage>(capacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val messages: Flow<AppMessage> = channel.receiveAsFlow()

    fun show(@StringRes text: Int, vararg args: Any) {
        channel.trySend(AppMessage(text, args.toList()))
    }
}

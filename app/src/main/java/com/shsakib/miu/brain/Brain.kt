package com.shsakib.miu.brain

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

sealed interface BrainState {
    data object NoModel : BrainState
    data object Loading : BrainState
    data class Ready(val gpu: Boolean) : BrainState
    data class Error(val msg: String) : BrainState
}

/** Miu's brain: an open-source LLM running fully on the phone with LiteRT-LM. */
class Brain(private val ctx: Context) {
    private val dispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private var engine: Engine? = null
    private var conv: Conversation? = null

    val state = MutableStateFlow<BrainState>(BrainState.NoModel)
    var turns = 0; private set
    var path: String? = null; private set
    var gpu = false; private set
    val ready get() = state.value is BrainState.Ready

    private fun make(p: String, useGpu: Boolean): Engine {
        val e = Engine(
            EngineConfig(
                modelPath = p,
                backend = if (useGpu) Backend.GPU() else Backend.CPU(),
                cacheDir = ctx.cacheDir.path,
            )
        )
        e.initialize()
        return e
    }

    suspend fun load(p: String, useGpu: Boolean) = withContext(dispatcher) {
        releaseNow()
        state.value = BrainState.Loading
        try {
            engine = make(p, useGpu); gpu = useGpu
        } catch (e: Throwable) {
            if (!useGpu) { state.value = BrainState.Error(e.message ?: e.toString()); return@withContext }
            try {
                engine = make(p, false); gpu = false
            } catch (e2: Throwable) {
                state.value = BrainState.Error(e2.message ?: e2.toString()); return@withContext
            }
        }
        path = p
        state.value = BrainState.Ready(gpu)
    }

    suspend fun newConversation(system: String) = withContext(dispatcher) {
        val e = engine ?: return@withContext
        runCatching { conv?.close() }
        conv = e.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(system),
                samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7),
            )
        )
        turns = 0
    }

    fun hasConversation() = conv != null

    /** Streams the reply piece by piece. */
    fun stream(text: String): Flow<String> = flow {
        val c = conv ?: error("কথোপকথন শুরু হয়নি")
        turns++
        c.sendMessageAsync(text).collect { emit(it.toString()) }
    }.flowOn(dispatcher)

    suspend fun cancel() = withContext(dispatcher) { runCatching { conv?.cancelProcess() } }

    suspend fun release() = withContext(dispatcher) { releaseNow(); state.value = BrainState.NoModel }

    private fun releaseNow() {
        runCatching { conv?.close() }; conv = null
        runCatching { engine?.close() }; engine = null
        path = null
    }
}

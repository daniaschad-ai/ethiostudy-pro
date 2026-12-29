package com.ethiostudy.engine

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

enum class ThinkingMode { FAST, BALANCED, THINKING }

sealed interface RethinkState {
    data object Drafting : RethinkState
    data object Reviewing : RethinkState
    data class Streaming(val text: String) : RethinkState
    data object Done : RethinkState
}

class RethinkStateMachine {
    fun run(
        engine: LocalStudyEngine,
        prompt: String,
        mode: ThinkingMode,
    ): Flow<RethinkState> = flow {
        emit(RethinkState.Drafting)
        val passCount = when (mode) {
            ThinkingMode.FAST -> 0
            ThinkingMode.BALANCED -> 1
            ThinkingMode.THINKING -> 2
        }

        repeat(passCount + 1) { passIndex ->
            if (passIndex > 0) emit(RethinkState.Reviewing)
            var draft = ""
            engine.streamDraft(prompt, passIndex).collect { chunk ->
                if (passIndex == passCount) {
                    emit(RethinkState.Streaming(chunk))
                } else {
                    draft += chunk
                }
            }
        }
        emit(RethinkState.Done)
    }
}


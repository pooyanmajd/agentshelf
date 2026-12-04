package com.agentshelf.app.install

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class InstallOutcome(
    val status: String,
    val message: String,
    val packageName: String? = null,
)

object InstallOutcomeBus {
    private val mutable = MutableStateFlow<InstallOutcome?>(null)
    val current = mutable.asStateFlow()

    fun publish(outcome: InstallOutcome) {
        mutable.value = outcome
    }
}

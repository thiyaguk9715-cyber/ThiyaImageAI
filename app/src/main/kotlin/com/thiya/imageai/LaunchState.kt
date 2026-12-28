package com.thiya.imageai

enum class ScreenState {
    CONNECTING,
    WAITING_FOR_TAB_COVER,
    TAB_OPEN,
    PAUSED_BEFORE_LAUNCH,
    ERROR,
}

enum class ErrorReason {
    OFFLINE,
    NO_BROWSER,
}

enum class ResumeAction {
    NONE,
    FINISH_APP,
    RECHECK_AND_LAUNCH,
}

data class LaunchUiState(
    val screenState: ScreenState = ScreenState.CONNECTING,
    val errorReason: ErrorReason = ErrorReason.OFFLINE,
    val isNetworkAvailable: Boolean = false,
)

/**
 * Deterministic lifecycle state machine preventing infinite relaunch loops
 * when closing a Custom Tab while preserving clean behavior across rotation,
 * app switching, and offline retries.
 */
class LaunchStateMachine(
    initialState: LaunchUiState = LaunchUiState(),
) {
    var state: LaunchUiState = initialState
        private set

    fun onInitialLaunch(isOnline: Boolean): LaunchUiState {
        state = if (isOnline) {
            LaunchUiState(
                screenState = ScreenState.CONNECTING,
                errorReason = ErrorReason.OFFLINE,
                isNetworkAvailable = true,
            )
        } else {
            LaunchUiState(
                screenState = ScreenState.ERROR,
                errorReason = ErrorReason.OFFLINE,
                isNetworkAvailable = false,
            )
        }
        return state
    }

    fun onLaunchDispatched(usedCustomTabs: Boolean): LaunchUiState {
        state = state.copy(
            screenState = if (usedCustomTabs) {
                ScreenState.WAITING_FOR_TAB_COVER
            } else {
                ScreenState.TAB_OPEN
            },
        )
        return state
    }

    fun onLaunchFailedNoBrowser(): LaunchUiState {
        state = state.copy(
            screenState = ScreenState.ERROR,
            errorReason = ErrorReason.NO_BROWSER,
        )
        return state
    }

    fun onActivityPaused(): LaunchUiState {
        state = when (state.screenState) {
            ScreenState.WAITING_FOR_TAB_COVER -> state.copy(screenState = ScreenState.TAB_OPEN)
            ScreenState.CONNECTING -> state.copy(screenState = ScreenState.PAUSED_BEFORE_LAUNCH)
            else -> state
        }
        return state
    }

    fun onActivityResumed(): ResumeAction {
        return when (state.screenState) {
            ScreenState.TAB_OPEN -> ResumeAction.FINISH_APP
            ScreenState.PAUSED_BEFORE_LAUNCH -> ResumeAction.RECHECK_AND_LAUNCH
            else -> ResumeAction.NONE
        }
    }

    fun onRetry(isOnline: Boolean): LaunchUiState {
        state = if (isOnline) {
            LaunchUiState(
                screenState = ScreenState.CONNECTING,
                errorReason = ErrorReason.OFFLINE,
                isNetworkAvailable = true,
            )
        } else {
            LaunchUiState(
                screenState = ScreenState.ERROR,
                errorReason = ErrorReason.OFFLINE,
                isNetworkAvailable = false,
            )
        }
        return state
    }

    fun onNetworkChanged(isOnline: Boolean): LaunchUiState {
        state = state.copy(isNetworkAvailable = isOnline)
        return state
    }

    companion object {
        const val KEY_SCREEN_STATE = "screen_state"
        const val KEY_ERROR_REASON = "error_reason"
        const val KEY_NETWORK_AVAILABLE = "network_available"

        fun restore(
            screenStateName: String?,
            errorReasonName: String?,
            isNetworkAvailable: Boolean,
        ): LaunchStateMachine? {
            val screen = ScreenState.entries.firstOrNull { it.name == screenStateName }
                ?: return null
            val reason = ErrorReason.entries.firstOrNull { it.name == errorReasonName }
                ?: ErrorReason.OFFLINE
            return LaunchStateMachine(
                LaunchUiState(
                    screenState = screen,
                    errorReason = reason,
                    isNetworkAvailable = isNetworkAvailable,
                ),
            )
        }
    }
}

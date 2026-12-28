package com.thiya.imageai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchStateMachineTest {

    @Test
    fun onlineLaunch_opensTabAndFinishesWhenUserBacksOut() {
        val machine = LaunchStateMachine()
        assertEquals(ScreenState.CONNECTING, machine.onInitialLaunch(isOnline = true).screenState)
        assertEquals(ResumeAction.NONE, machine.onActivityResumed())

        assertEquals(
            ScreenState.WAITING_FOR_TAB_COVER,
            machine.onLaunchDispatched(usedCustomTabs = true).screenState,
        )
        assertEquals(ScreenState.TAB_OPEN, machine.onActivityPaused().screenState)
        assertEquals(ResumeAction.FINISH_APP, machine.onActivityResumed())
    }

    @Test
    fun offlineLaunch_showsErrorThenRecoversOnRetry() {
        val machine = LaunchStateMachine()
        val offline = machine.onInitialLaunch(isOnline = false)
        assertEquals(ScreenState.ERROR, offline.screenState)
        assertEquals(ErrorReason.OFFLINE, offline.errorReason)
        assertFalse(offline.isNetworkAvailable)

        val reconnected = machine.onNetworkChanged(isOnline = true)
        assertEquals(ScreenState.ERROR, reconnected.screenState)
        assertTrue(reconnected.isNetworkAvailable)

        val retrying = machine.onRetry(isOnline = true)
        assertEquals(ScreenState.CONNECTING, retrying.screenState)
    }

    @Test
    fun pauseBeforeLaunch_rechecksAndLaunchesOnResume() {
        val machine = LaunchStateMachine()
        machine.onInitialLaunch(isOnline = true)
        assertEquals(ScreenState.PAUSED_BEFORE_LAUNCH, machine.onActivityPaused().screenState)
        assertEquals(ResumeAction.RECHECK_AND_LAUNCH, machine.onActivityResumed())
    }

    @Test
    fun externalBrowserFallback_marksTabOpenImmediately() {
        val machine = LaunchStateMachine()
        machine.onInitialLaunch(isOnline = true)
        assertEquals(
            ScreenState.TAB_OPEN,
            machine.onLaunchDispatched(usedCustomTabs = false).screenState,
        )
        assertEquals(ResumeAction.FINISH_APP, machine.onActivityResumed())
    }

    @Test
    fun restorePreservesTabOpenAcrossConfigurationChange() {
        val restored = LaunchStateMachine.restore(
            screenStateName = ScreenState.TAB_OPEN.name,
            errorReasonName = ErrorReason.OFFLINE.name,
            isNetworkAvailable = true,
        )
        assertNotNull(restored)
        assertEquals(ResumeAction.FINISH_APP, restored!!.onActivityResumed())
    }

    @Test
    fun noBrowserFailure_showsNoBrowserErrorState() {
        val machine = LaunchStateMachine()
        machine.onInitialLaunch(isOnline = true)
        val err = machine.onLaunchFailedNoBrowser()
        assertEquals(ScreenState.ERROR, err.screenState)
        assertEquals(ErrorReason.NO_BROWSER, err.errorReason)
    }
}

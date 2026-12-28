package com.thiya.imageai

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.thiya.imageai.databinding.ActivityMainBinding

/**
 * Single lightweight launcher activity dedicated exclusively to opening
 * https://arena.ai/image immediately in AndroidX Browser Custom Tabs.
 *
 * - No extra home screen, no text/video shortcuts, no ads, no tracking.
 * - Preserves full Google Sign-In session, uploads, comparisons, downloads,
 *   and Tamil/English prompt input inside the user's browser engine.
 * - Presents a minimal AMOLED pure black Nothing OS offline card with Retry
 *   whenever no network connection or browser provider is available.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var stateMachine: LaunchStateMachine
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var customTabLauncher: CustomTabLauncher

    private val mainHandler = Handler(Looper.getMainLooper())
    private var launchStartedAtMs: Long = 0L
    private var pendingLaunchRunnable: Runnable? = null
    private var isLaunchInFlight: Boolean = false
    private var keepSplashOnScreen: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { keepSplashOnScreen }

        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
        )

        networkMonitor = NetworkMonitor(this)
        customTabLauncher = CustomTabLauncher(this)

        val restored = savedInstanceState?.let { bundle ->
            LaunchStateMachine.restore(
                screenStateName = bundle.getString(LaunchStateMachine.KEY_SCREEN_STATE),
                errorReasonName = bundle.getString(LaunchStateMachine.KEY_ERROR_REASON),
                isNetworkAvailable = bundle.getBoolean(
                    LaunchStateMachine.KEY_NETWORK_AVAILABLE,
                    false,
                ),
            )
        }

        // If recreated while a Custom Tab is already open or finished, close cleanly once resumed
        if (restored != null && restored.state.screenState == ScreenState.TAB_OPEN) {
            stateMachine = restored
            keepSplashOnScreen = false
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyEdgeToEdgeInsets()
        configureBackHandling()
        configureRetryButton()

        if (restored != null && restored.state.screenState == ScreenState.ERROR) {
            stateMachine = restored
            keepSplashOnScreen = false
            renderErrorState(stateMachine.state)
            return
        }

        stateMachine = restored ?: LaunchStateMachine()
        val isOnline = networkMonitor.isOnline()
        val initial = stateMachine.onInitialLaunch(isOnline)
        keepSplashOnScreen = false

        if (initial.screenState == ScreenState.CONNECTING) {
            showLaunchingOverlay()
            beginWarmupAndLaunch()
        } else {
            renderErrorState(initial)
        }
    }

    override fun onStart() {
        super.onStart()
        networkMonitor.register { isOnline ->
            val current = stateMachine.onNetworkChanged(isOnline)
            if (current.screenState == ScreenState.ERROR && current.errorReason == ErrorReason.OFFLINE) {
                updateOfflineStatusBanner(isOnline)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::stateMachine.isInitialized) return

        when (stateMachine.onActivityResumed()) {
            ResumeAction.FINISH_APP -> {
                finish()
            }
            ResumeAction.RECHECK_AND_LAUNCH -> {
                val online = networkMonitor.isOnline()
                val next = stateMachine.onInitialLaunch(online)
                if (next.screenState == ScreenState.CONNECTING) {
                    showLaunchingOverlay()
                    beginWarmupAndLaunch()
                } else {
                    renderErrorState(next)
                }
            }
            ResumeAction.NONE -> Unit
        }
    }

    override fun onPause() {
        cancelPendingLaunch()
        if (::customTabLauncher.isInitialized) {
            customTabLauncher.cancelPendingWarmup()
        }
        if (::stateMachine.isInitialized) {
            stateMachine.onActivityPaused()
        }
        super.onPause()
    }

    override fun onStop() {
        if (::networkMonitor.isInitialized) {
            networkMonitor.unregister()
        }
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::stateMachine.isInitialized) {
            outState.putString(
                LaunchStateMachine.KEY_SCREEN_STATE,
                stateMachine.state.screenState.name,
            )
            outState.putString(
                LaunchStateMachine.KEY_ERROR_REASON,
                stateMachine.state.errorReason.name,
            )
            outState.putBoolean(
                LaunchStateMachine.KEY_NETWORK_AVAILABLE,
                stateMachine.state.isNetworkAvailable,
            )
        }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        cancelPendingLaunch()
        if (::customTabLauncher.isInitialized) {
            customTabLauncher.release()
        }
        if (::networkMonitor.isInitialized) {
            networkMonitor.unregister()
        }
        super.onDestroy()
    }

    private fun applyEdgeToEdgeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            view.updatePadding(
                left = bars.left,
                top = bars.top,
                right = bars.right,
                bottom = bars.bottom,
            )
            insets
        }
    }

    private fun configureBackHandling() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    finish()
                }
            },
        )
    }

    private fun configureRetryButton() {
        binding.retryButton.setOnClickListener { button ->
            if (isLaunchInFlight) return@setOnClickListener
            button.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

            val online = networkMonitor.isOnline()
            if (!online && stateMachine.state.errorReason == ErrorReason.OFFLINE) {
                shakeCardForOfflineFeedback()
                updateOfflineStatusBanner(false)
                return@setOnClickListener
            }

            setRetryLoading(true)
            stateMachine.onRetry(online)
            if (online) {
                showLaunchingOverlay()
                beginWarmupAndLaunch()
            } else {
                setRetryLoading(false)
                renderErrorState(stateMachine.state)
            }
        }
    }

    private fun showLaunchingOverlay() {
        binding.errorScrollView.isVisible = false
        binding.launchContainer.isVisible = true
        binding.splashLogo.alpha = 0.85f
        binding.splashLogo.scaleX = 0.94f
        binding.splashLogo.scaleY = 0.94f
        binding.splashLogo.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220L)
            .setInterpolator(DecelerateInterpolator())
            .start()
        launchStartedAtMs = SystemClock.elapsedRealtime()
    }

    private fun beginWarmupAndLaunch() {
        if (isLaunchInFlight) return
        isLaunchInFlight = true
        cancelPendingLaunch()

        customTabLauncher.warmUpAndLaunch { resolvedPackage ->
            val elapsed = SystemClock.elapsedRealtime() - launchStartedAtMs
            val remainingDelay = (AppConfig.MIN_SPLASH_DISPLAY_MS - elapsed).coerceAtLeast(0L)

            val runnable = Runnable {
                pendingLaunchRunnable = null
                isLaunchInFlight = false
                setRetryLoading(false)

                if (isFinishing || isDestroyed) return@Runnable
                if (stateMachine.state.screenState != ScreenState.CONNECTING) return@Runnable

                when (customTabLauncher.launch(this, resolvedPackage)) {
                    CustomTabLauncher.LaunchResult.LaunchedInCustomTab -> {
                        stateMachine.onLaunchDispatched(usedCustomTabs = true)
                    }
                    CustomTabLauncher.LaunchResult.LaunchedInExternalBrowser -> {
                        stateMachine.onLaunchDispatched(usedCustomTabs = false)
                        finish()
                    }
                    CustomTabLauncher.LaunchResult.NoBrowserAvailable -> {
                        val errorState = stateMachine.onLaunchFailedNoBrowser()
                        renderErrorState(errorState)
                    }
                }
            }
            pendingLaunchRunnable = runnable
            mainHandler.postDelayed(runnable, remainingDelay)
        }
    }

    private fun renderErrorState(uiState: LaunchUiState) {
        isLaunchInFlight = false
        setRetryLoading(false)
        binding.launchContainer.isVisible = false
        binding.errorScrollView.isVisible = true

        // Apply max card width on tablets / landscape split-screen windows
        val maxCardWidth = resources.getDimensionPixelSize(R.dimen.card_max_width)
        val screenWidth = resources.displayMetrics.widthPixels -
            resources.getDimensionPixelSize(R.dimen.spacing_md) * 2
        binding.errorCard.layoutParams = binding.errorCard.layoutParams.apply {
            width = minOf(maxCardWidth, screenWidth.coerceAtLeast(0))
        }

        if (uiState.errorReason == ErrorReason.NO_BROWSER) {
            binding.statusPill.setBackgroundResource(R.drawable.bg_status_pill_offline)
            binding.statusDot.setBackgroundResource(R.drawable.dot_red)
            binding.statusText.setText(R.string.no_browser_badge)
            binding.errorTitle.setText(R.string.no_browser_title)
            binding.errorMessage.setText(R.string.no_browser_message)
        } else {
            binding.errorTitle.setText(R.string.offline_title)
            updateOfflineStatusBanner(uiState.isNetworkAvailable)
        }

        binding.errorCard.alpha = 0f
        binding.errorCard.translationY = 18f * resources.displayMetrics.density
        binding.errorCard.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(260L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun updateOfflineStatusBanner(isOnline: Boolean) {
        if (isOnline) {
            binding.statusPill.setBackgroundResource(R.drawable.bg_status_pill_online)
            binding.statusDot.setBackgroundResource(R.drawable.dot_white)
            binding.statusText.setText(R.string.online_badge)
            binding.errorMessage.setText(R.string.offline_reconnected_message)
            binding.statusText.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        } else {
            binding.statusPill.setBackgroundResource(R.drawable.bg_status_pill_offline)
            binding.statusDot.setBackgroundResource(R.drawable.dot_red)
            binding.statusText.setText(R.string.offline_badge)
            binding.errorMessage.setText(R.string.offline_message)
            binding.statusText.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        }
    }

    private fun setRetryLoading(loading: Boolean) {
        binding.retryButton.isEnabled = !loading
        binding.retryContent.isVisible = !loading
        binding.retryProgress.isVisible = loading
    }

    private fun shakeCardForOfflineFeedback() {
        val distance = 7f * resources.displayMetrics.density
        binding.errorCard.animate().cancel()
        binding.errorCard.animate()
            .translationX(-distance)
            .setDuration(45L)
            .withEndAction {
                binding.errorCard.animate()
                    .translationX(distance)
                    .setDuration(60L)
                    .withEndAction {
                        binding.errorCard.animate()
                            .translationX(0f)
                            .setDuration(55L)
                            .start()
                    }
                    .start()
            }
            .start()
    }

    private fun cancelPendingLaunch() {
        pendingLaunchRunnable?.let(mainHandler::removeCallbacks)
        pendingLaunchRunnable = null
        isLaunchInFlight = false
    }
}

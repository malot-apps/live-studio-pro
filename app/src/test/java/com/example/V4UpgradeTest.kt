package com.example

import com.example.ads.AdManager
import com.example.ads.AdNetworkAdapter
import com.example.model.AdLoadState
import com.example.model.AdNetworkType
import com.example.model.AdPlacement
import com.example.model.BroadcastState
import com.example.model.PaymentValidation
import com.example.model.RemoteAdsConfig
import com.example.model.SocialJoinPromptConfig
import com.example.model.SocialLinks
import com.example.model.SocialPromptState
import com.example.model.StudioTab
import com.example.model.UserEntitlement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V4UpgradeTest {

    private class FakeAdapter(
        override val networkType: AdNetworkType,
        private val shouldInit: Boolean,
        private val shouldLoad: Boolean,
        private val errMsg: String = "mock failure",
    ) : AdNetworkAdapter {
        override val displayName: String = networkType.label
        override var lastError: String = ""
        override fun initialize(config: RemoteAdsConfig): Boolean {
            if (!shouldInit) {
                lastError = errMsg
                return false
            }
            lastError = ""
            return true
        }
        override fun loadPlacement(placement: AdPlacement, config: RemoteAdsConfig): Boolean {
            if (!shouldLoad) {
                lastError = errMsg
                return false
            }
            lastError = ""
            return true
        }
        override fun isReady(placement: AdPlacement): Boolean = shouldInit && shouldLoad
    }

    @Test
    fun unityPrimaryLoadsWithoutFallback() {
        val manager = AdManager(
            unityAdapter = FakeAdapter(AdNetworkType.UNITY_ADS, shouldInit = true, shouldLoad = true),
            startIoAdapter = FakeAdapter(AdNetworkType.START_IO, shouldInit = true, shouldLoad = true),
        )
        val cfg = RemoteAdsConfig(
            enabled = true,
            primaryNetwork = AdNetworkType.UNITY_ADS.id,
            fallbackEnabled = true,
            unityGameId = "5712345",
            testMode = false,
        )
        manager.updateConfig(cfg, nowMs = 1000L)
        assertEquals(AdNetworkType.UNITY_ADS, manager.diagnostics.value.activeNetwork)
        assertFalse(manager.diagnostics.value.fallbackUsed)
        assertEquals(AdLoadState.READY, manager.diagnostics.value.bannerState)
    }

    @Test
    fun unityFailureFallsBackToStartIo() {
        val manager = AdManager(
            unityAdapter = FakeAdapter(AdNetworkType.UNITY_ADS, shouldInit = false, shouldLoad = false, errMsg = "Unity Game ID missing"),
            startIoAdapter = FakeAdapter(AdNetworkType.START_IO, shouldInit = true, shouldLoad = true),
        )
        val cfg = RemoteAdsConfig(
            enabled = true,
            primaryNetwork = AdNetworkType.UNITY_ADS.id,
            fallbackEnabled = true,
            startIoAppId = "209876543",
            testMode = false,
        )
        manager.updateConfig(cfg, nowMs = 2000L)
        assertEquals(AdNetworkType.START_IO, manager.diagnostics.value.activeNetwork)
        assertTrue(manager.diagnostics.value.fallbackUsed)
        assertEquals("", manager.diagnostics.value.lastError)
    }

    @Test
    fun bothNetworksFailDisablesAllAdsAndRecordsError() {
        val manager = AdManager(
            unityAdapter = FakeAdapter(AdNetworkType.UNITY_ADS, shouldInit = false, shouldLoad = false, errMsg = "Unity down"),
            startIoAdapter = FakeAdapter(AdNetworkType.START_IO, shouldInit = false, shouldLoad = false, errMsg = "Start.io down"),
        )
        val cfg = RemoteAdsConfig(
            enabled = true,
            bannerEnabled = true,
            interstitialEnabled = true,
            rewardedEnabled = true,
            fallbackEnabled = true,
            testMode = false,
        )
        manager.updateConfig(cfg, nowMs = 3000L)
        assertNull(manager.diagnostics.value.activeNetwork)
        assertTrue(manager.diagnostics.value.lastError.contains("Unity"))
        assertTrue(manager.diagnostics.value.lastError.contains("Start.io"))
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.DASHBOARD))
        assertFalse(manager.canShowInterstitial(cfg, BroadcastState.Idle, isRecording = false, nowMs = 999_999L))
        assertFalse(manager.canShowRewarded(cfg, BroadcastState.Idle, isRecording = false))
    }

    @Test
    fun fallbackDisabledDoesNotUseSecondaryNetwork() {
        val manager = AdManager(
            unityAdapter = FakeAdapter(AdNetworkType.UNITY_ADS, shouldInit = false, shouldLoad = false, errMsg = "Unity error"),
            startIoAdapter = FakeAdapter(AdNetworkType.START_IO, shouldInit = true, shouldLoad = true),
        )
        val cfg = RemoteAdsConfig(enabled = true, primaryNetwork = AdNetworkType.UNITY_ADS.id, fallbackEnabled = false, testMode = false)
        val chosen = manager.loadPlacementWithFallback(AdPlacement.BANNER, cfg, nowMs = 4000L)
        assertNull(chosen)
        assertEquals(AdLoadState.FAILED, manager.diagnostics.value.bannerState)
    }

    @Test
    fun bannerRestrictedToNonStreamingTabsAndSuppressedDuringLiveRecordingPaymentAndPremium() {
        val manager = AdManager(
            unityAdapter = FakeAdapter(AdNetworkType.UNITY_ADS, true, true),
            startIoAdapter = FakeAdapter(AdNetworkType.START_IO, true, true),
        )
        val cfg = RemoteAdsConfig(enabled = true, bannerEnabled = true, nativeEnabled = true, interstitialEnabled = true, testMode = true)
        manager.updateConfig(cfg, nowMs = 1000L)

        // Non-streaming tabs allowed when idle
        assertTrue(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.DASHBOARD))
        assertTrue(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.ANALYTICS))
        assertTrue(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.SETTINGS))

        // Streaming/editing tabs forbidden
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.STUDIO))
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.SOURCES))
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.SCENES))

        // Live, recording, payment screen, and active Premium suppress EVERYTHING
        val liveState = BroadcastState.Live(
            endpoint = "rtmps://live-api-s.facebook.com",
            startedAtMs = 1000L,
            uptimeSec = 10L,
            actualFps = 30f,
            bitrateKbps = 2500,
            framesSent = 300L,
            droppedFrames = 0L,
            bytesSent = 100_000L,
            audioActive = true,
        )
        assertFalse(manager.canShowBanner(cfg, liveState, isRecording = false, activeTab = StudioTab.DASHBOARD))
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = true, activeTab = StudioTab.SETTINGS))
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.DASHBOARD, isPaymentOpen = true))
        assertFalse(manager.canShowBanner(cfg, BroadcastState.Idle, isRecording = false, activeTab = StudioTab.DASHBOARD, isPremiumAdFree = true))
        assertFalse(manager.canShowInterstitial(cfg, BroadcastState.Idle, isRecording = false, nowMs = 500_000L, isPaymentOpen = true))
        assertFalse(manager.canShowInterstitial(cfg, BroadcastState.Idle, isRecording = false, nowMs = 500_000L, isPremiumAdFree = true))
        assertFalse(manager.canShowRewarded(cfg, liveState, isRecording = false))
        assertFalse(manager.canShowRewarded(cfg, BroadcastState.Idle, isRecording = false, isPremiumActive = true))
    }

    @Test
    fun entitlementActiveAndExpiryRestoreFreeTierCorrectly() {
        val now = 1_700_000_000_000L
        val ent = UserEntitlement(
            active = true,
            packageId = "pro_30d",
            packageName = "Studio Pro Monthly",
            removeAds = true,
            unlockMultiDest = true,
            unlockProThemes = true,
            durationDays = 30,
            startedAtMs = now - 86_400_000L,
            expiresAtMs = now + 86_400_000L,
        )
        assertTrue(ent.isActiveAt(now))
        assertTrue(ent.shouldRemoveAds(now))
        assertTrue(ent.hasMultiDestUnlock(now))
        assertTrue(ent.remainingLabel(now).contains("1d"))

        val afterExpiry = now + 86_400_001L
        assertFalse(ent.isActiveAt(afterExpiry))
        assertFalse(ent.shouldRemoveAds(afterExpiry))
        assertFalse(ent.hasMultiDestUnlock(afterExpiry))
        assertFalse(ent.hasProThemesUnlock(afterExpiry))
        assertEquals("Expired", ent.remainingLabel(afterExpiry))
    }

    @Test
    fun paymentValidationAcceptsValidBdNumbersAndRejectsBadInputs() {
        assertTrue(PaymentValidation.isValidBdPhone("01712345678"))
        assertTrue(PaymentValidation.isValidBdPhone("+8801912345678"))
        assertFalse(PaymentValidation.isValidBdPhone("01112345678")) // invalid operator digit
        assertFalse(PaymentValidation.isValidBdPhone("12345"))

        assertEquals("AB12CD34", PaymentValidation.normalizeTrxId("ab-12 cd 34"))
        assertTrue(PaymentValidation.isValidTrxId("9K7G5F4D2A"))
        assertFalse(PaymentValidation.isValidTrxId("abc")) // too short
        assertFalse(PaymentValidation.isValidTrxId("!!!"))
    }

    @Test
    fun socialJoinPromptRespectsFrequencyCapsBroadcastProtectionAndHttps() {
        val links = SocialLinks(telegram = "https://t.me/livestudiopro", facebook = "http://insecure.example")
        val cfg = SocialJoinPromptConfig(enabled = true, platform = "telegram", intervalHours = 24, maxShows = 2)
        val now = 100_000_000L

        assertTrue(SocialPromptState().shouldShow(cfg, links, now, isProtected = false))
        // Protected during broadcast/payment
        assertFalse(SocialPromptState().shouldShow(cfg, links, now, isProtected = true))
        // Respects cooldown interval
        assertFalse(SocialPromptState(lastShownMs = now - 3_600_000L, shownCount = 1).shouldShow(cfg, links, now, isProtected = false))
        assertTrue(SocialPromptState(lastShownMs = now - 25 * 3_600_000L, shownCount = 1).shouldShow(cfg, links, now, isProtected = false))
        // Respects maxShows cap
        assertFalse(SocialPromptState(lastShownMs = 0L, shownCount = 2).shouldShow(cfg, links, now, isProtected = false))
        // Respects permanent dismiss
        assertFalse(SocialPromptState(dismissedForever = true).shouldShow(cfg, links, now, isProtected = false))
        // Blocks non-HTTPS URLs
        assertFalse(SocialPromptState().shouldShow(cfg.copy(platform = "facebook"), links, now, isProtected = false))
    }
}

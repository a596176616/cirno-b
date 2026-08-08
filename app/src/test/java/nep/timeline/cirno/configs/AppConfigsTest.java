package nep.timeline.cirno.configs;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import nep.timeline.cirno.GlobalVars;
import nep.timeline.cirno.configs.checkers.AppConfigs;
import nep.timeline.cirno.configs.settings.ApplicationSettings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * AppConfigs 纯判定逻辑测试：通过注入 GlobalVars.applicationSettings 控制配置内容。
 */
public class AppConfigsTest {

    private ApplicationSettings settings;

    @Before
    public void setUp() {
        settings = ApplicationSettings.ensureInitialized(null);
        GlobalVars.applicationSettings = settings;
    }

    @After
    public void tearDown() {
        GlobalVars.applicationSettings = null;
    }

    @Test
    public void blackApp_byPolicyKey() {
        assertFalse(AppConfigs.isBlackApp("com.test.app", 0));
        settings.blackApps.add("com.test.app#0");
        assertTrue(AppConfigs.isBlackApp("com.test.app", 0));
        assertFalse(AppConfigs.isBlackApp("com.test.app", 1)); // 不同用户
        assertFalse(AppConfigs.isBlackApp("", 0)); // 空包名安全
        assertFalse(AppConfigs.isBlackApp(null, 0));
    }

    @Test
    public void whiteApp_userOrBuiltin() {
        assertFalse(AppConfigs.isWhiteApp("com.test.app", 0));
        settings.whiteApps.add("com.test.app#0");
        assertTrue(AppConfigs.isWhiteApp("com.test.app", 0));
        // 内建白名单（CommonConstants）始终豁免
        assertTrue(AppConfigs.isWhiteApp("com.android.shell", 0));
        assertTrue(AppConfigs.isWhiteApp("com.miui.home", 0));
    }

    @Test
    public void backgroundPlayAllowed() {
        assertFalse(AppConfigs.isBackgroundPlayAllowed("com.test.app", 0));
        settings.backgroundPlayApps.add("com.test.app#0");
        assertTrue(AppConfigs.isBackgroundPlayAllowed("com.test.app", 0));
    }

    @Test
    public void locationUseAllowed() {
        assertFalse(AppConfigs.isLocationUseAllowed("com.test.app", 0));
        settings.locationUseApps.add("com.test.app#0");
        assertTrue(AppConfigs.isLocationUseAllowed("com.test.app", 0));
    }

    @Test
    public void networkMessageAllowed() {
        assertFalse(AppConfigs.isNetworkMessageAllowed("com.test.app", 0));
        settings.networkMessageApps.add("com.test.app#0");
        assertTrue(AppConfigs.isNetworkMessageAllowed("com.test.app", 0));
    }

    @Test
    public void networkSpeedAllowed() {
        assertFalse(AppConfigs.isNetworkSpeedAllowed("com.test.app", 0));
        settings.networkSpeedApps.add("com.test.app#0");
        assertTrue(AppConfigs.isNetworkSpeedAllowed("com.test.app", 0));
        assertTrue(AppConfigs.hasAnyNetworkSpeedApps());
    }

    @Test
    public void autostartBlocked() {
        assertFalse(AppConfigs.isAutostartBlocked("com.test.app", 0));
        settings.blockAutostartApps.add("com.test.app#0");
        assertTrue(AppConfigs.isAutostartBlocked("com.test.app", 0));
    }

    @Test
    public void processExclusion_exactAndPrefix() {
        assertFalse(AppConfigs.isProcessExcludedFromFreeze("com.test.app", 0, ":push"));
        settings.frozenProcessExclusions.add("com.test.app#0#:push");
        assertTrue(AppConfigs.isProcessExcludedFromFreeze("com.test.app", 0, ":push"));
        assertFalse(AppConfigs.isProcessExcludedFromFreeze("com.test.app", 0, ":other"));
        assertFalse(AppConfigs.isProcessExcludedFromFreeze(null, 0, ":push"));
        assertFalse(AppConfigs.isProcessExcludedFromFreeze("com.test.app", 0, null));

        assertTrue(AppConfigs.getExcludedProcesses("com.test.app", 0).contains(":push"));
        assertTrue(AppConfigs.getExcludedProcesses("com.test.app", 0).size() == 1);
        assertTrue(AppConfigs.getExcludedProcesses("com.other", 0).isEmpty());
    }

    @Test
    public void memoryTrim_defaultsEnabled() {
        assertTrue(AppConfigs.isMemoryTrimEnabled("com.test.app", 0));
        settings.memoryTrimDisabledApps.add("com.test.app#0");
        assertFalse(AppConfigs.isMemoryTrimEnabled("com.test.app", 0));
        assertTrue(AppConfigs.isMemoryTrimEnabled("", 0)); // 空包名 → 默认开启
        assertTrue(AppConfigs.hasMemoryTrimConfig("com.test.app", 0));
        assertFalse(AppConfigs.hasMemoryTrimConfig("com.other", 0));
    }

    @Test
    public void memoryTrimGc_defaultsEnabled() {
        assertTrue(AppConfigs.isMemoryTrimGcEnabled("com.test.app", 0));
        settings.memoryTrimGcDisabledApps.add("com.test.app#0");
        assertFalse(AppConfigs.isMemoryTrimGcEnabled("com.test.app", 0));
        assertTrue(AppConfigs.hasMemoryTrimGcConfig("com.test.app", 0));
    }

    @Test
    public void backgroundOomAdj_validRangeAndDefaults() {
        assertEquals(AppConfigs.BACKGROUND_OOM_ADJ_DEFAULT, AppConfigs.getBackgroundOomAdj("com.test.app", 0));
        assertFalse(AppConfigs.isValidBackgroundOomAdj(-1));
        assertTrue(AppConfigs.isValidBackgroundOomAdj(0));
        assertTrue(AppConfigs.isValidBackgroundOomAdj(999));
        assertFalse(AppConfigs.isValidBackgroundOomAdj(1000));

        settings.backgroundOomAdjApps.put("com.test.app#0", 100);
        assertEquals(100, AppConfigs.getBackgroundOomAdj("com.test.app", 0));
        assertTrue(AppConfigs.hasBackgroundOomAdj("com.test.app", 0));

        // 越界值会被从配置中移除（set 时 isValidBackgroundOomAdj 为 false → remove）
        AppConfigs.setBackgroundOomAdj("com.test.app", 0, 5000);
        assertEquals(AppConfigs.BACKGROUND_OOM_ADJ_DEFAULT, AppConfigs.getBackgroundOomAdj("com.test.app", 0));
    }

    @Test
    public void setCapability_roundTrip() {
        AppConfigs.setBlackApp("com.test.app", 0, true);
        assertTrue(AppConfigs.isBlackApp("com.test.app", 0));
        AppConfigs.setBlackApp("com.test.app", 0, false);
        assertFalse(AppConfigs.isBlackApp("com.test.app", 0));

        AppConfigs.setWhiteApp("com.test.app", 0, true);
        assertTrue(AppConfigs.isWhiteApp("com.test.app", 0));
        AppConfigs.setWhiteApp("com.test.app", 0, false);
        assertFalse(AppConfigs.isWhiteApp("com.test.app", 0));

        AppConfigs.setBackgroundPlayAllowed("com.test.app", 0, true);
        assertTrue(AppConfigs.isBackgroundPlayAllowed("com.test.app", 0));
        AppConfigs.setLocationUseAllowed("com.test.app", 0, true);
        assertTrue(AppConfigs.isLocationUseAllowed("com.test.app", 0));
        AppConfigs.setNetworkMessageAllowed("com.test.app", 0, true);
        assertTrue(AppConfigs.isNetworkMessageAllowed("com.test.app", 0));
        AppConfigs.setAutostartBlocked("com.test.app", 0, true);
        assertTrue(AppConfigs.isAutostartBlocked("com.test.app", 0));
    }

    @Test
    public void setProcessExcluded_roundTrip() {
        AppConfigs.setProcessExcludedFromFreeze("com.test.app", 0, ":push", true);
        assertTrue(AppConfigs.isProcessExcludedFromFreeze("com.test.app", 0, ":push"));
        AppConfigs.setProcessExcludedFromFreeze("com.test.app", 0, ":push", false);
        assertFalse(AppConfigs.isProcessExcludedFromFreeze("com.test.app", 0, ":push"));
    }
}
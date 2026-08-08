package nep.timeline.cirno.utils;

import android.content.pm.ApplicationInfo;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;

import nep.timeline.cirno.GlobalVars;
import nep.timeline.cirno.configs.policy.FreezeExemption;
import nep.timeline.cirno.configs.settings.ApplicationSettings;
import nep.timeline.cirno.entity.AppRecord;
import nep.timeline.cirno.entity.AppState;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

/**
 * FreezeExemptionChecker 优先级分支的 JVM 单元测试。
 *
 * 设计要点：
 * 1. AppConfigs 判定走真实实现（注入 GlobalVars.applicationSettings 控制场景）
 * 2. 依赖 Android 运行时数据源的工具类必须 mock：
 *    - AccessibilityServiceData：真实实现依赖 TextUtils.isEmpty（stub 下返回 false，
 *      导致对 null 值执行 split() 抛 NPE）
 *    - AutofillData / CredentialData：静态会话表，无 Android 依赖但统一 mock 保证确定性
 *    - InputMethodData：已确认 stub 下安全，但用例需要 true 时单独 mock
 * 3. mockStatic 不嵌套（同一类只 mock 一次）
 */
public class FreezeExemptionCheckerTest {

    private AppRecord record;
    private AppState state;

    @Before
    public void setUp() {
        ApplicationInfo info = new ApplicationInfo();
        info.packageName = "com.test.app";
        info.uid = 10001; // 非系统 uid
        info.flags = 0;
        try (MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
            pkg.when(() -> PKGUtils.getUserId(anyInt())).thenReturn(0);
            record = new AppRecord(info);
        }
        state = record.getAppState();
        GlobalVars.applicationSettings = ApplicationSettings.ensureInitialized(null);
    }

    @After
    public void tearDown() {
        GlobalVars.applicationSettings = null;
    }

    private static ApplicationSettings settings() {
        return GlobalVars.applicationSettings;
    }

    private static AppRecord newRecordWithUserId(int userId) {
        ApplicationInfo info = new ApplicationInfo();
        info.packageName = "com.test.app";
        info.uid = 10001;
        info.flags = 0;
        try (MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
            pkg.when(() -> PKGUtils.getUserId(anyInt())).thenReturn(userId);
            return new AppRecord(info);
        }
    }

    /** 默认数据源：无障碍/自动填充/凭据 均无会话 */
    private void withDataMocks(Runnable body) {
        try (MockedStatic<AccessibilityServiceData> acc = mockStatic(AccessibilityServiceData.class);
             MockedStatic<AutofillData> autofill = mockStatic(AutofillData.class);
             MockedStatic<CredentialData> cred = mockStatic(CredentialData.class)) {
            acc.when(() -> AccessibilityServiceData.isEnabledAccessibilityApp(anyString())).thenReturn(false);
            autofill.when(() -> AutofillData.hasActiveSession(any(AppRecord.class))).thenReturn(false);
            cred.when(() -> CredentialData.hasActiveSession(any(AppRecord.class))).thenReturn(false);
            body.run();
        }
    }

    // ---- 提前返回分支（零 mock） ----

    @Test
    public void nullRecord_returnsNull() {
        assertNull(FreezeExemptionChecker.check(null));
    }

    @Test
    public void alreadyFrozen_returnsNull() {
        record.setFrozen(true);
        assertNull(FreezeExemptionChecker.check(record));
    }

    @Test
    public void waitingNotification_exempt() {
        state.setWaitingNotification(true);
        assertEquals(FreezeExemption.WAITING_PUSH_RESPONSE, FreezeExemptionChecker.check(record));
    }

    @Test
    public void visible_exemptEvenIfBlacklisted() {
        settings().blackApps.add("com.test.app#0");
        state.setVisible(true);
        assertEquals(FreezeExemption.VISIBLE, FreezeExemptionChecker.check(record));
    }

    @Test
    public void blacklisted_notExempt() {
        settings().blackApps.add("com.test.app#0");
        assertNull(FreezeExemptionChecker.check(record));
    }

    // ---- 需走到深层判定的分支（withDataMocks） ----

    @Test
    public void whitelisted_exempt() {
        settings().whiteApps.add("com.test.app#0");
        withDataMocks(() -> assertEquals(FreezeExemption.WHITELIST, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void audio_exempt() {
        settings().backgroundPlayApps.add("com.test.app#0");
        state.setAudio(true);
        withDataMocks(() -> assertEquals(FreezeExemption.AUDIO, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void location_exempt() {
        settings().locationUseApps.add("com.test.app#0");
        state.setLocation(true);
        withDataMocks(() -> assertEquals(FreezeExemption.LOCATION, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void recording_exempt() {
        state.setRecording(true);
        withDataMocks(() -> assertEquals(FreezeExemption.RECORDING, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void camera_exempt() {
        state.addCameraId("cam-1");
        withDataMocks(() -> assertEquals(FreezeExemption.CAMERA, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void vpn_exempt() {
        state.setVpn(true);
        withDataMocks(() -> assertEquals(FreezeExemption.VPN, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void networkSpeed_exempt() {
        settings().networkSpeedApps.add("com.test.app#0");
        state.setNetworkActive(true);
        withDataMocks(() -> assertEquals(FreezeExemption.NETWORK_SPEED, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void noExemption_returnsNull() {
        withDataMocks(() -> assertNull(FreezeExemptionChecker.check(record)));
    }

    @Test
    public void systemApp_exempt() {
        // uid < FIRST_APPLICATION_UID → isSystemApp 返回 true（真实逻辑）
        ApplicationInfo sysInfo = new ApplicationInfo();
        sysInfo.packageName = "com.android.phone";
        sysInfo.uid = 1000;
        sysInfo.flags = 0;
        AppRecord sysRecord;
        try (MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
            pkg.when(() -> PKGUtils.getUserId(anyInt())).thenReturn(0);
            sysRecord = new AppRecord(sysInfo);
        }
        withDataMocks(() -> assertEquals(FreezeExemption.SYSTEM, FreezeExemptionChecker.check(sysRecord)));
    }

    @Test
    public void systemFlag_exempt() {
        // FLAG_SYSTEM 位 → isSystemApp 返回 true（真实逻辑）
        ApplicationInfo sysInfo = new ApplicationInfo();
        sysInfo.packageName = "com.test.sys";
        sysInfo.uid = 10001;
        sysInfo.flags = ApplicationInfo.FLAG_SYSTEM;
        AppRecord sysRecord;
        try (MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
            pkg.when(() -> PKGUtils.getUserId(anyInt())).thenReturn(0);
            sysRecord = new AppRecord(sysInfo);
        }
        withDataMocks(() -> assertEquals(FreezeExemption.SYSTEM, FreezeExemptionChecker.check(sysRecord)));
    }

    @Test
    public void builtinWhitelist_exempt() {
        // com.android.shell 在 CommonConstants 内建白名单（真实实现）
        ApplicationInfo info = new ApplicationInfo();
        info.packageName = "com.android.shell";
        info.uid = 10001;
        info.flags = 0;
        AppRecord shellRecord;
        try (MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
            pkg.when(() -> PKGUtils.getUserId(anyInt())).thenReturn(0);
            shellRecord = new AppRecord(info);
        }
        withDataMocks(() -> assertEquals(FreezeExemption.WHITELIST, FreezeExemptionChecker.check(shellRecord)));
    }

    // ---- 数据源命中分支（单独 mockStatic，不嵌套） ----

    @Test
    public void accessibility_exempt() {
        try (MockedStatic<AccessibilityServiceData> acc = mockStatic(AccessibilityServiceData.class)) {
            acc.when(() -> AccessibilityServiceData.isEnabledAccessibilityApp(anyString())).thenReturn(true);
            assertEquals(FreezeExemption.ACCESSIBILITY, FreezeExemptionChecker.check(record));
        }
    }

    @Test
    public void inputMethod_exempt() {
        withDataMocks(() -> {
            try (MockedStatic<InputMethodData> ime = mockStatic(InputMethodData.class)) {
                ime.when(() -> InputMethodData.isCurrentInputMethod(record)).thenReturn(true);
                assertEquals(FreezeExemption.INPUT, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void autofill_exempt() {
        try (MockedStatic<AccessibilityServiceData> acc = mockStatic(AccessibilityServiceData.class);
             MockedStatic<AutofillData> autofill = mockStatic(AutofillData.class);
             MockedStatic<CredentialData> cred = mockStatic(CredentialData.class)) {
            acc.when(() -> AccessibilityServiceData.isEnabledAccessibilityApp(anyString())).thenReturn(false);
            autofill.when(() -> AutofillData.hasActiveSession(any(AppRecord.class))).thenReturn(true);
            cred.when(() -> CredentialData.hasActiveSession(any(AppRecord.class))).thenReturn(false);
            assertEquals(FreezeExemption.AUTOFILL, FreezeExemptionChecker.check(record));
        }
    }

    @Test
    public void credential_exempt() {
        try (MockedStatic<AccessibilityServiceData> acc = mockStatic(AccessibilityServiceData.class);
             MockedStatic<AutofillData> autofill = mockStatic(AutofillData.class);
             MockedStatic<CredentialData> cred = mockStatic(CredentialData.class)) {
            acc.when(() -> AccessibilityServiceData.isEnabledAccessibilityApp(anyString())).thenReturn(false);
            autofill.when(() -> AutofillData.hasActiveSession(any(AppRecord.class))).thenReturn(false);
            cred.when(() -> CredentialData.hasActiveSession(any(AppRecord.class))).thenReturn(true);
            assertEquals(FreezeExemption.CREDENTIAL, FreezeExemptionChecker.check(record));
        }
    }
}
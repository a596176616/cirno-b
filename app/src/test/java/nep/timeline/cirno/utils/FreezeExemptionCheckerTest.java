package nep.timeline.cirno.utils;

import android.content.pm.ApplicationInfo;

import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;

import nep.timeline.cirno.configs.checkers.AppConfigs;
import nep.timeline.cirno.configs.policy.FreezeExemption;
import nep.timeline.cirno.entity.AppRecord;
import nep.timeline.cirno.entity.AppState;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

/**
 * FreezeExemptionChecker 15 个优先级分支的 JVM 单元测试。
 * 依赖的静态工具类全部用 Mockito mockStatic 控制场景。
 */
public class FreezeExemptionCheckerTest {

    private AppRecord record;
    private AppState state;

    @Before
    public void setUp() {
        ApplicationInfo info = new ApplicationInfo();
        info.packageName = "com.test.app";
        info.uid = 10001;
        info.flags = 0;
        try (MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
            pkg.when(() -> PKGUtils.getUserId(anyInt())).thenReturn(0);
            record = new AppRecord(info);
        }
        state = record.getAppState();
    }

    /** 默认把所有静态依赖置为"无豁免"，然后按用例逐个打开 */
    private void withDefaultMocks(Runnable body) {
        try (MockedStatic<AppConfigs> cfg = mockStatic(AppConfigs.class);
             MockedStatic<AccessibilityServiceData> acc = mockStatic(AccessibilityServiceData.class);
             MockedStatic<InputMethodData> ime = mockStatic(InputMethodData.class);
             MockedStatic<AutofillData> autofill = mockStatic(AutofillData.class);
             MockedStatic<CredentialData> cred = mockStatic(CredentialData.class);
             MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
            cfg.when(() -> AppConfigs.isBlackApp(anyString(), anyInt())).thenReturn(false);
            cfg.when(() -> AppConfigs.isWhiteApp(anyString(), anyInt())).thenReturn(false);
            cfg.when(() -> AppConfigs.isBackgroundPlayAllowed(anyString(), anyInt())).thenReturn(false);
            cfg.when(() -> AppConfigs.isLocationUseAllowed(anyString(), anyInt())).thenReturn(false);
            cfg.when(() -> AppConfigs.isNetworkSpeedAllowed(anyString(), anyInt())).thenReturn(false);
            acc.when(() -> AccessibilityServiceData.isEnabledAccessibilityApp(anyString())).thenReturn(false);
            ime.when(() -> InputMethodData.isCurrentInputMethod(record)).thenReturn(false);
            autofill.when(() -> AutofillData.hasActiveSession(record)).thenReturn(false);
            cred.when(() -> CredentialData.hasActiveSession(record)).thenReturn(false);
            pkg.when(() -> PKGUtils.isSystemApp(record.getApplicationInfo())).thenReturn(false);
            body.run();
        }
    }

    @Test
    public void nullRecord_returnsNull() {
        assertNull(FreezeExemptionChecker.check(null));
    }

    @Test
    public void alreadyFrozen_returnsNull() {
        record.setFrozen(true);
        withDefaultMocks(() -> assertNull(FreezeExemptionChecker.check(record)));
    }

    @Test
    public void waitingNotification_exempt() {
        state.setWaitingNotification(true);
        withDefaultMocks(() -> assertEquals(FreezeExemption.WAITING_PUSH_RESPONSE, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void visible_exemptEvenIfBlacklisted() {
        // 优先级：visible 在 black 之前，可见即豁免（黑名单也拦不住前台应用）
        state.setVisible(true);
        withDefaultMocks(() -> {
            try (MockedStatic<AppConfigs> cfg = mockStatic(AppConfigs.class)) {
                cfg.when(() -> AppConfigs.isBlackApp(anyString(), anyInt())).thenReturn(true);
                assertEquals(FreezeExemption.VISIBLE, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void blacklisted_notExempt() {
        withDefaultMocks(() -> {
            try (MockedStatic<AppConfigs> cfg = mockStatic(AppConfigs.class)) {
                cfg.when(() -> AppConfigs.isBlackApp(anyString(), anyInt())).thenReturn(true);
                assertNull(FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void accessibility_exempt() {
        withDefaultMocks(() -> {
            try (MockedStatic<AccessibilityServiceData> acc = mockStatic(AccessibilityServiceData.class)) {
                acc.when(() -> AccessibilityServiceData.isEnabledAccessibilityApp(anyString())).thenReturn(true);
                assertEquals(FreezeExemption.ACCESSIBILITY, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void whitelisted_exempt() {
        withDefaultMocks(() -> {
            try (MockedStatic<AppConfigs> cfg = mockStatic(AppConfigs.class)) {
                cfg.when(() -> AppConfigs.isWhiteApp(anyString(), anyInt())).thenReturn(true);
                assertEquals(FreezeExemption.WHITELIST, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void inputMethod_exempt() {
        withDefaultMocks(() -> {
            try (MockedStatic<InputMethodData> ime = mockStatic(InputMethodData.class)) {
                ime.when(() -> InputMethodData.isCurrentInputMethod(record)).thenReturn(true);
                assertEquals(FreezeExemption.INPUT, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void autofill_exempt() {
        withDefaultMocks(() -> {
            try (MockedStatic<AutofillData> autofill = mockStatic(AutofillData.class)) {
                autofill.when(() -> AutofillData.hasActiveSession(record)).thenReturn(true);
                assertEquals(FreezeExemption.AUTOFILL, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void credential_exempt() {
        withDefaultMocks(() -> {
            try (MockedStatic<CredentialData> cred = mockStatic(CredentialData.class)) {
                cred.when(() -> CredentialData.hasActiveSession(record)).thenReturn(true);
                assertEquals(FreezeExemption.CREDENTIAL, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void systemApp_exempt() {
        withDefaultMocks(() -> {
            try (MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
                pkg.when(() -> PKGUtils.isSystemApp(record.getApplicationInfo())).thenReturn(true);
                assertEquals(FreezeExemption.SYSTEM, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void builtinWhitelist_exempt() {
        // com.android.shell 是 CommonConstants 内建白名单（真实实现，不 mock）
        ApplicationInfo info = new ApplicationInfo();
        info.packageName = "com.android.shell";
        info.uid = 10001;
        info.flags = 0;
        AppRecord shellRecord;
        try (MockedStatic<PKGUtils> pkg = mockStatic(PKGUtils.class)) {
            pkg.when(() -> PKGUtils.getUserId(anyInt())).thenReturn(0);
            shellRecord = new AppRecord(info);
        }
        withDefaultMocks(() -> assertEquals(FreezeExemption.WHITELIST, FreezeExemptionChecker.check(shellRecord)));
    }

    @Test
    public void audio_exempt() {
        state.setAudio(true);
        withDefaultMocks(() -> {
            try (MockedStatic<AppConfigs> cfg = mockStatic(AppConfigs.class)) {
                cfg.when(() -> AppConfigs.isBackgroundPlayAllowed(anyString(), anyInt())).thenReturn(true);
                assertEquals(FreezeExemption.AUDIO, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void location_exempt() {
        state.setLocation(true);
        withDefaultMocks(() -> {
            try (MockedStatic<AppConfigs> cfg = mockStatic(AppConfigs.class)) {
                cfg.when(() -> AppConfigs.isLocationUseAllowed(anyString(), anyInt())).thenReturn(true);
                assertEquals(FreezeExemption.LOCATION, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void recording_exempt() {
        state.setRecording(true);
        withDefaultMocks(() -> assertEquals(FreezeExemption.RECORDING, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void camera_exempt() {
        state.addCameraId("cam-1");
        withDefaultMocks(() -> assertEquals(FreezeExemption.CAMERA, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void vpn_exempt() {
        state.setVpn(true);
        withDefaultMocks(() -> assertEquals(FreezeExemption.VPN, FreezeExemptionChecker.check(record)));
    }

    @Test
    public void networkSpeed_exempt() {
        state.setNetworkActive(true);
        withDefaultMocks(() -> {
            try (MockedStatic<AppConfigs> cfg = mockStatic(AppConfigs.class)) {
                cfg.when(() -> AppConfigs.isNetworkSpeedAllowed(anyString(), anyInt())).thenReturn(true);
                assertEquals(FreezeExemption.NETWORK_SPEED, FreezeExemptionChecker.check(record));
            }
        });
    }

    @Test
    public void noExemption_returnsNull() {
        withDefaultMocks(() -> assertNull(FreezeExemptionChecker.check(record)));
    }
}
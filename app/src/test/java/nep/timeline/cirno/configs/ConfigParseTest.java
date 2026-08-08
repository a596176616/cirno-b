package nep.timeline.cirno.configs;

import com.google.gson.Gson;

import org.junit.Test;

import nep.timeline.cirno.configs.settings.ApplicationSettings;
import nep.timeline.cirno.configs.settings.GlobalSettings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 配置模型默认值与钳制逻辑的 JVM 单元测试（纯 JSON/模型逻辑，不触 root）。
 */
public class ConfigParseTest {

    // ---- GlobalSettings 默认值 ----

    @Test
    public void globalSettings_defaults() {
        GlobalSettings s = new GlobalSettings();
        assertEquals("auto", s.hookType);
        assertEquals("uid", s.freezerMode);
        assertEquals(5, s.freezeDelay);
        assertEquals(30, s.wakeFreezeDelay);
        assertEquals(102400, s.networkSpeedThreshold);
        assertFalse(s.bootFreezeAll);
        assertTrue(s.compactionEnabled);
        assertEquals(8, s.compactionDelay);
        assertEquals(10, s.compactionThrottle);
        assertEquals("info", s.logLevel);
    }

    @Test
    public void ensureInitialized_null_returnsDefaults() {
        GlobalSettings s = GlobalSettings.ensureInitialized(null);
        assertNotNull(s);
        assertEquals("auto", s.hookType);
        assertEquals(5, s.freezeDelay);
    }

    @Test
    public void ensureInitialized_clampsInvalidValues() {
        GlobalSettings s = new GlobalSettings();
        s.freezeDelay = -1;        // 负值 → 5
        s.wakeFreezeDelay = 0;     // <1 → 30
        s.dozeDelay = 0;           // <1 → 20
        s.compactionDelay = 0;     // <1 → 8
        s.compactionThrottle = 0;  // <1 → 10
        s.networkSpeedThreshold = 0; // <1 → 102400
        s.memoryTrimDelay = 0;     // <1 → 5
        s.memoryTrimLevel = 7;     // 非法档位 → 60
        s.memoryTrimThrottle = 0;  // <1 → 600
        s.freezerMode = "bad";     // 非法 → uid
        s.logLevel = "verbose";    // 非法 → info
        s.hookType = null;         // → auto
        GlobalSettings.ensureInitialized(s);
        assertEquals(5, s.freezeDelay);
        assertEquals(30, s.wakeFreezeDelay);
        assertEquals(20, s.dozeDelay);
        assertEquals(8, s.compactionDelay);
        assertEquals(10, s.compactionThrottle);
        assertEquals(102400, s.networkSpeedThreshold);
        assertEquals(5, s.memoryTrimDelay);
        assertEquals(60, s.memoryTrimLevel);
        assertEquals(600, s.memoryTrimThrottle);
        assertEquals("uid", s.freezerMode);
        assertEquals("info", s.logLevel);
        assertEquals("auto", s.hookType);
    }

    @Test
    public void ensureInitialized_keepsValidValues() {
        GlobalSettings s = new GlobalSettings();
        s.freezeDelay = 3;
        s.freezerMode = "frozen";
        s.memoryTrimLevel = 40;
        GlobalSettings.ensureInitialized(s);
        assertEquals(3, s.freezeDelay);
        assertEquals("frozen", s.freezerMode);
        assertEquals(40, s.memoryTrimLevel);
    }

    // ---- Gson 往返 ----

    @Test
    public void gsonRoundTrip_preservesFields() {
        Gson gson = new Gson();
        GlobalSettings s = new GlobalSettings();
        s.freezeDelay = 7;
        s.hookType = GlobalSettings.HOOK_TYPE_REKERNEL;
        s.compactionEnabled = false;

        String json = gson.toJson(s);
        GlobalSettings restored = gson.fromJson(json, GlobalSettings.class);

        assertEquals(7, restored.freezeDelay);
        assertEquals(GlobalSettings.HOOK_TYPE_REKERNEL, restored.hookType);
        assertFalse(restored.compactionEnabled);
    }

    @Test
    public void gsonEmptyJson_keepsConstructorDefaults() {
        Gson gson = new Gson();
        // Gson 会调用无参构造器，未出现在 JSON 中的字段保留构造器默认值
        GlobalSettings restored = gson.fromJson("{}", GlobalSettings.class);
        assertNotNull(restored);
        assertEquals(5, restored.freezeDelay);
        assertEquals("uid", restored.freezerMode);
    }

    // ---- ApplicationSettings ----

    @Test
    public void applicationSettings_ensureInitialized_populatesCollections() {
        ApplicationSettings s = ApplicationSettings.ensureInitialized(null);
        assertNotNull(s.blackApps);
        assertNotNull(s.whiteApps);
        assertNotNull(s.backgroundPlayApps);
        assertNotNull(s.locationUseApps);
        assertNotNull(s.networkMessageApps);
        assertNotNull(s.networkSpeedApps);
        assertNotNull(s.blockAutostartApps);
        assertNotNull(s.frozenProcessExclusions);
        assertNotNull(s.memoryTrimDisabledApps);
        assertNotNull(s.memoryTrimGcDisabledApps);
        assertNotNull(s.backgroundOomAdjApps);
    }

    @Test
    public void applicationSettings_ensureInitialized_fixesNullCollections() {
        ApplicationSettings s = new ApplicationSettings();
        s.blackApps = null;
        s.backgroundOomAdjApps = null;
        ApplicationSettings.ensureInitialized(s);
        assertNotNull(s.blackApps);
        assertNotNull(s.backgroundOomAdjApps);
    }

    @Test
    public void gsonRoundTrip_applicationSettings() {
        Gson gson = new Gson();
        ApplicationSettings s = new ApplicationSettings();
        s.blackApps.add("com.test#0");
        s.backgroundOomAdjApps.put("com.test#0", 100);

        String json = gson.toJson(s);
        ApplicationSettings restored = gson.fromJson(json, ApplicationSettings.class);

        assertTrue(restored.blackApps.contains("com.test#0"));
        assertEquals(100, (int) restored.backgroundOomAdjApps.get("com.test#0"));
        assertNotNull(restored.whiteApps); // Gson 序列化空集合输出 []，反序列化得到空集合（非 null）
    }
}
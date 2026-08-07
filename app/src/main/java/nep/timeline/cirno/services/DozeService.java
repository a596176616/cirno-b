package nep.timeline.cirno.services;

import android.os.Binder;
import android.os.Handler;
import android.os.Process;
import android.view.Display;

import java.util.Set;

import nep.timeline.cirno.GlobalVars;
import nep.timeline.cirno.configs.settings.GlobalSettings;
import nep.timeline.cirno.entity.AppRecord;
import nep.timeline.cirno.log.Log;
import nep.timeline.cirno.reflect.CakeReflection;
import nep.timeline.cirno.threads.Handlers;
import nep.timeline.cirno.utils.FreezeExemptionChecker;
import nep.timeline.cirno.utils.PKGUtils;

public class DozeService {
    private static final int STATE_MACHINE_MAX_STEPS = 20;

    private static volatile Object deviceIdleController;
    private static volatile boolean dozeForced;
    private static volatile boolean screenOn = true;
    private static volatile AppRecord screenOffForegroundApp;
    private static final Handler handler = Handlers.makeHandler("Doze");
    private static final Runnable dozeRunnable = DozeService::enterDoze;

    private DozeService() {
    }

    public static boolean isEnabled() {
        GlobalSettings settings = GlobalVars.globalSettings;
        return settings != null && settings.dozeOnScreenLockEnabled;
    }

    public static void onDeviceIdleControllerReady(Object instance) {
        deviceIdleController = instance;
        syncWhitelistRemoval();
    }

    public static void onScreenStateChanged(int state) {
        if (state != Display.STATE_OFF && state != Display.STATE_ON)
            return;

        boolean on = state == Display.STATE_ON;
        screenOn = on;

        if (on) {
            handler.removeCallbacks(dozeRunnable);
            exitDoze();
        } else {
            if (!isEnabled())
                return;
            screenOffForegroundApp = findForegroundApp();
            handler.removeCallbacks(dozeRunnable);
            handler.postDelayed(dozeRunnable, 1000L * GlobalVars.globalSettings.dozeDelay);
        }
    }

    private static AppRecord findForegroundApp() {
        for (AppRecord appRecord : AppService.getAllRecordsSnapshot()) {
            if (appRecord != null && appRecord.getAppState() != null && appRecord.getAppState().isVisible())
                return appRecord;
        }
        return null;
    }

    private static void enterDoze() {
        if (!isEnabled() || screenOn || deviceIdleController == null)
            return;

        syncWhitelistRemoval();
        if (!deepDoze())
            return;

        freezeBackgroundApps();
    }

    private static boolean deepDoze() {
        try {
            Object instance = deviceIdleController;
            CakeReflection.setBooleanField(instance, "mDeepEnabled", true);
            CakeReflection.setBooleanField(instance, "mForceIdle", true);
            CakeReflection.callMethod(instance, "becomeInactiveIfAppropriateLocked");

            int stateIdle = CakeReflection.getStaticIntField(instance.getClass(), "STATE_IDLE");
            int state = CakeReflection.getIntField(instance, "mState");
            int guard = 0;
            while (state != stateIdle && guard++ < STATE_MACHINE_MAX_STEPS) {
                CakeReflection.callMethod(instance, "stepIdleStateLocked", "android");
                int next = CakeReflection.getIntField(instance, "mState");
                if (next == state) {
                    Log.w("Doze 状态机无法推进，放弃强制进入");
                    return false;
                }
                state = next;
            }

            dozeForced = true;
            Log.i("Doze 已强制进入");
            return true;
        } catch (Throwable e) {
            Log.e("Doze 强制进入失败", e);
            return false;
        }
    }

    private static void exitDoze() {
        AppRecord appRecord = screenOffForegroundApp;
        screenOffForegroundApp = null;
        if (appRecord != null && appRecord.isFrozen())
            FreezerService.thaw(appRecord);

        if (!dozeForced)
            return;
        dozeForced = false;

        try {
            CakeReflection.callMethod(deviceIdleController, "exitForceIdleLocked");
            Log.i("Doze 已退出");
        } catch (Throwable e) {
            Log.e("Doze 退出失败", e);
        }
    }

    private static void freezeBackgroundApps() {
        int count = 0;
        for (AppRecord appRecord : AppService.getAllRecordsSnapshot()) {
            if (appRecord == null || appRecord.isFrozen())
                continue;
            FreezerService.freezer(appRecord);
            count++;
        }
        Log.i("Doze 冻结后台应用 " + count);
    }

    /**
     * 持久移除策略：把 Cirno 判定为目标（应冻结）的应用从系统 Doze 白名单移除，
     * 幂等可重复执行；关闭开关不恢复。
     */
    public static void syncWhitelistRemoval() {
        Object instance = deviceIdleController;
        if (instance == null || !isEnabled())
            return;

        try {
            Object whitelist = CakeReflection.getObjectField(instance, "mPowerSaveWhitelistUserApps");
            if (!(whitelist instanceof Set<?> set) || set.isEmpty())
                return;

            for (Object item : set) {
                if (!(item instanceof String pkg))
                    continue;
                AppRecord appRecord = AppService.get(pkg, 0);
                if (appRecord == null)
                    continue;
                if (FreezeExemptionChecker.check(appRecord) == null) {
                    CakeReflection.callMethod(instance, "removePowerSaveWhitelistAppInternal", pkg);
                    Log.i("Doze 目标应用移出白名单 " + pkg);
                }
            }
        } catch (Throwable e) {
            Log.e("Doze 白名单同步失败", e);
        }
    }

    public static boolean shouldBlockWhitelistAdd(String pkg) {
        if (!isEnabled() || pkg == null)
            return false;

        int uid = Binder.getCallingUid();
        if (uid < Process.FIRST_APPLICATION_UID)
            return false;

        AppRecord appRecord = AppService.get(pkg, PKGUtils.getUserId(uid));
        return appRecord != null && FreezeExemptionChecker.check(appRecord) == null;
    }
}

package nep.timeline.cirno.hooks.android.doze;

import android.os.Build;

import java.util.List;

import nep.timeline.cirno.framework.MethodHook;
import nep.timeline.cirno.log.Log;
import nep.timeline.cirno.reflect.CakeHooker;
import nep.timeline.cirno.services.DozeService;

public class DozeHook {
    public DozeHook(ClassLoader classLoader) {
        new DeviceIdleControllerOnStartHook(classLoader);
        new ScreenStateHook(classLoader);
        new PowerSaveWhitelistAddsHook(classLoader);
    }

    private static class DeviceIdleControllerOnStartHook extends MethodHook {
        DeviceIdleControllerOnStartHook(ClassLoader classLoader) {
            super(classLoader);
        }

        @Override
        public String getTargetClass() {
            return "com.android.server.deviceidle.DeviceIdleController";
        }

        @Override
        public String getTargetMethod() {
            return "onStart";
        }

        @Override
        public Object[] getTargetParam() {
            return new Object[0];
        }

        @Override
        public CakeHooker.Callback getTargetHook() {
            return new CakeHooker.Callback() {
                @Override
                public void call(CakeHooker.AfterHookCallback callback) {
                    DozeService.onDeviceIdleControllerReady(callback.getThisObject());
                }
            };
        }
    }

    private static class ScreenStateHook extends MethodHook {
        ScreenStateHook(ClassLoader classLoader) {
            super(classLoader);
        }

        @Override
        public String getTargetClass() {
            return "com.android.server.display.DisplayPowerController";
        }

        @Override
        public String getTargetMethod() {
            return "setScreenState";
        }

        @Override
        public Object[] getTargetParam() {
            return new Object[]{int.class, boolean.class};
        }

        @Override
        public CakeHooker.Callback getTargetHook() {
            return new CakeHooker.Callback() {
                @Override
                public void call(CakeHooker.AfterHookCallback callback) {
                    if (!Boolean.TRUE.equals(callback.result))
                        return;

                    Object[] args = callback.getArgs();
                    if (args == null || args.length < 1)
                        return;

                    DozeService.onScreenStateChanged((int) args[0]);
                }
            };
        }
    }

    private static class PowerSaveWhitelistAddsHook extends MethodHook {
        PowerSaveWhitelistAddsHook(ClassLoader classLoader) {
            super(classLoader);
        }

        @Override
        public String getTargetClass() {
            return "com.android.server.deviceidle.DeviceIdleController$BinderService";
        }

        @Override
        public String getTargetMethod() {
            return "addPowerSaveWhitelistApps";
        }

        @Override
        public Object[] getTargetParam() {
            return new Object[]{List.class};
        }

        @Override
        public int getMinVersion() {
            return Build.VERSION_CODES.R;
        }

        @Override
        public CakeHooker.Callback getTargetHook() {
            return new CakeHooker.Callback() {
                @Override
                public void call(CakeHooker.BeforeHookCallback callback) {
                    Object[] args = callback.getArgs();
                    if (args == null || args.length < 1 || !(args[0] instanceof List<?> list))
                        return;

                    for (Object item : list) {
                        if (item instanceof String pkg && DozeService.shouldBlockWhitelistAdd(pkg)) {
                            Log.i("Doze 拦截批量加白 " + list);
                            callback.returnAndSkip(null);
                            return;
                        }
                    }
                }
            };
        }
    }
}

package nep.timeline.cirno.framework;

import io.github.libxposed.api.XposedModule;

public class XposedInstance {
    private static XposedModule module;

    public static void setModule(XposedModule module) {
        XposedInstance.module = module;
    }

    public static void clearModule() {
        XposedInstance.module = null;
    }
}

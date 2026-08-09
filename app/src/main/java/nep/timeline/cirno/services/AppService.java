package nep.timeline.cirno.services;

import android.content.pm.ApplicationInfo;
import android.os.Process;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.concurrent.ConcurrentHashMap;

import nep.timeline.cirno.entity.AppRecord;
import nep.timeline.cirno.log.Log;
import nep.timeline.cirno.utils.PKGUtils;

public class AppService {
    private static final Map<Integer, Map<String, AppRecord>> APP_RECORD_MAP = new ConcurrentHashMap<>();
    private static final Map<Integer, List<AppRecord>> UID_RECORD_MAP = new ConcurrentHashMap<>();

    public static AppRecord get(String packageName, int userId) {
        if (packageName == null || packageName.equals("android"))
            return null;

        Map<String, AppRecord> appRecords = APP_RECORD_MAP.computeIfAbsent(userId, k -> new ConcurrentHashMap<>());

        return appRecords.computeIfAbsent(packageName, pkg -> {
            try {
                ApplicationInfo applicationInfo = ActivityManagerService.getApplicationInfo(pkg, userId);
                if (applicationInfo == null)
                    return null;
                return new AppRecord(applicationInfo);
            } catch (Throwable e) {
                // 反射查询临时失败：返回 null（ConcurrentHashMap 不缓存 null），下次查询自动重试，
                // 避免异常外泄打断调用方（如 ReKernel.restoreMonitorNetApps）
                Log.d("AppService.get failed pkg=" + pkg + " userId=" + userId, e);
                return null;
            }
        });
    }

    public static List<AppRecord> getByUid(int uid) {
        try {
            List<AppRecord> records = UID_RECORD_MAP.get(uid);
            if (records != null)
                return records;
            putAppToCacheByUid(uid);
            records = UID_RECORD_MAP.get(uid);
            if (records == null)
                return Collections.emptyList();
            return records;
        } catch (Throwable e) {
            Log.d("AppService getByUid uid=" + uid, e);
        }
        return Collections.emptyList();
    }

    private static synchronized void putAppToCacheByUid(int uid) {
        if (uid <= Process.SYSTEM_UID) {
            UID_RECORD_MAP.put(uid, Collections.emptyList());
            return;
        }

        String[] keys = ActivityManagerService.getPackagesForUid(uid);
        if (keys == null || keys.length == 0) {
            UID_RECORD_MAP.put(uid, Collections.emptyList());
            return;
        }

        List<AppRecord> appRecords = new ArrayList<>();
        for (String key : keys) {
            String[] split = key.split(":");
            int userId = split.length == 1 ? PKGUtils.getUserId(uid) : Integer.parseInt(split[1].trim());
            AppRecord appRecord = get(split[0], userId);
            if (appRecord != null)
                appRecords.add(appRecord);
        }

        UID_RECORD_MAP.put(uid, appRecords);
    }

    public static List<AppRecord> getAllRecordsSnapshot() {
        LinkedHashSet<AppRecord> records = new LinkedHashSet<>();
        for (Map<String, AppRecord> appRecords : APP_RECORD_MAP.values()) {
            if (appRecords == null || appRecords.isEmpty()) {
                continue;
            }
            records.addAll(appRecords.values());
        }
        return List.copyOf(records);
    }

    public static void clearRecords() {
        APP_RECORD_MAP.clear();
        UID_RECORD_MAP.clear();
    }

    /**
     * 移除指定应用的内存记录（应用已无活跃进程时调用）。
     * 同时清理 uid 条目，避免卸载重装后 uid 复用读到陈旧记录。
     */
    public static void removeApp(String packageName, int userId) {
        if (packageName == null || packageName.isEmpty())
            return;
        Map<String, AppRecord> appRecords = APP_RECORD_MAP.get(userId);
        if (appRecords == null)
            return;
        AppRecord removed = appRecords.remove(packageName);
        if (appRecords.isEmpty()) {
            APP_RECORD_MAP.remove(userId, appRecords);
        }
        if (removed != null) {
            UID_RECORD_MAP.remove(removed.getUid());
        }
    }

    public static List<Map<String, Object>> saveAppStates() {
        List<Map<String, Object>> states = new ArrayList<>();
        for (AppRecord appRecord : getAllRecordsSnapshot()) {
            if (appRecord == null)
                continue;
            HashMap<String, Object> state = new HashMap<>();
            state.put("packageName", appRecord.getPackageName());
            state.put("userId", appRecord.getUserId());
            state.put("appState", appRecord.getAppState().saveState());
            states.add(state);
        }
        return states;
    }

    public static void restoreAppStates(Object savedStates) {
        if (!(savedStates instanceof List<?> states))
            return;

        int restored = 0;
        for (Object value : states) {
            if (!(value instanceof Map<?, ?> state))
                continue;
            Object packageName = state.get("packageName");
            Object userId = state.get("userId");
            if (!(packageName instanceof String) || !(userId instanceof Integer))
                continue;

            AppRecord appRecord = get((String) packageName, (Integer) userId);
            if (appRecord == null)
                continue;
            appRecord.getAppState().restoreState(state.get("appState"));
            restored++;
        }
        Log.i("AppService restored app states: " + restored);
    }
}

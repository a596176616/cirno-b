package nep.timeline.cirno.utils;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

import nep.timeline.cirno.log.Log;

public class ProcUtils {
    private ProcUtils() {}

    public static String readWchan(int pid) {
        if (pid <= 0)
            return null;

        File file = new File("/proc/" + pid + "/wchan");
        if (!file.exists() || !file.canRead())
            return null;

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line = reader.readLine();
            return line == null ? null : line.trim();
        } catch (IOException e) {
            Log.w("Failed to read wchan for pid " + pid, e);
            return "";
        }
    }

    public static long readProcessCpuTime(int pid) {
        if (pid <= 0) return -1;
        String path = "/proc/" + pid + "/stat";
        File file = new File(path);
        if (!file.exists() || !file.canRead()) return -1;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line = reader.readLine();
            if (line == null) return -1;
            int rp = line.lastIndexOf(')');
            if (rp < 0 || rp + 3 >= line.length()) return -1;
            String[] tail = line.substring(rp + 2).split("\\s+");
            if (tail.length < 15) return -1;
            long utime = Long.parseLong(tail[11]);
            long stime = Long.parseLong(tail[12]);
            long cutime = Long.parseLong(tail[13]);
            long cstime = Long.parseLong(tail[14]);
            return utime + stime + cutime + cstime;
        } catch (Throwable ignored) {
        }
        return -1;
    }

    public static long readTotalCpuTime() {
        File file = new File("/proc/stat");
        if (!file.exists() || !file.canRead()) return -1;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line = reader.readLine();
            if (line == null || !line.startsWith("cpu ")) return -1;
            String[] parts = line.split("\\s+");
            long sum = 0;
            for (int i = 1; i < parts.length; i++) {
                try {
                    sum += Long.parseLong(parts[i]);
                } catch (NumberFormatException ignored) {
                }
            }
            return sum;
        } catch (Throwable ignored) {
        }
        return -1;
    }

    public static Long readRssFromStatusFile(String path) {
        File file = new File(path);
        if (!file.exists() || !file.canRead()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.startsWith("VmRSS:")) {
                    continue;
                }
                String[] parts = trimmed.split("\\s+");
                if (parts.length >= 2) {
                    return Long.parseLong(parts[1]);
                }
            }
        } catch (IOException | NumberFormatException ignored) {
        }
        return null;
    }
}

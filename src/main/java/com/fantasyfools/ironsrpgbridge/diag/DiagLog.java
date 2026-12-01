package com.fantasyfools.ironsrpgbridge.diag;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Structured, config-gated diagnostic logger writing at INFO level so entries
 * appear directly in {@code latest.log} without requiring debug log tuning.
 */
public final class DiagLog {

    private static final Set<String> ONCE_KEYS = ConcurrentHashMap.newKeySet();
    private static final Map<String, Long> RATE_LIMITED = new ConcurrentHashMap<>();

    private DiagLog() {
    }

    public static boolean isEnabled() {
        return !BridgeConfig.SPEC.isLoaded() || BridgeConfig.ENABLE_DIAGNOSTIC_LOGGING.get();
    }

    public static boolean isVerboseTickEnabled() {
        return isEnabled() && BridgeConfig.SPEC.isLoaded() && BridgeConfig.LOG_VERBOSE_TICKS.get();
    }

    public static void info(String category, String format, Object... args) {
        if (!isEnabled()) {
            return;
        }
        IronsRpgBridgeMod.LOGGER.info("[IRB-DIAG][{}] " + format, prepend(category, args));
    }

    public static void warn(String category, String format, Object... args) {
        if (!isEnabled()) {
            return;
        }
        IronsRpgBridgeMod.LOGGER.warn("[IRB-DIAG][{}] " + format, prepend(category, args));
    }

    public static void once(String key, String category, String format, Object... args) {
        if (!isEnabled()) {
            return;
        }
        if (ONCE_KEYS.add(key)) {
            IronsRpgBridgeMod.LOGGER.info("[IRB-DIAG][{}] " + format, prepend(category, args));
        }
    }

    public static void rateLimited(String key, long intervalMs, String category, String format, Object... args) {
        if (!isEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = RATE_LIMITED.get(key);
        if (last != null && (now - last) < intervalMs) {
            return;
        }
        RATE_LIMITED.put(key, now);
        IronsRpgBridgeMod.LOGGER.info("[IRB-DIAG][{}] " + format, prepend(category, args));
    }

    private static Object[] prepend(String category, Object[] args) {
        Object[] merged = new Object[args.length + 1];
        merged[0] = category;
        System.arraycopy(args, 0, merged, 1, args.length);
        return merged;
    }
}

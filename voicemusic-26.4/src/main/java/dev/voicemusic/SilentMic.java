package dev.voicemusic;

import java.lang.reflect.Proxy;

/** Implements Simple Voice Chat's Microphone interface: one silent frame every 20 ms. */
public final class SilentMic {
    private static final int FRAME = 960;
    private static final long FRAME_NANOS = 20_000_000L;

    public static Object create() {
        try {
            Class<?> type = Class.forName("de.maxhenkel.voicechat.voice.client.microphone.Microphone");
            boolean[] started = {false};
            long[] next = {0};
            return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "start": started[0] = true; next[0] = System.nanoTime(); return null;
                    case "stop":
                    case "close": started[0] = false; return null;
                    case "isStarted": return started[0];
                    case "isOpen": return true;
                    case "isDisconnected": return false;
                    case "available": return System.nanoTime() >= next[0] ? FRAME : 0;
                    case "read":
                        // don't try to catch up after a long pause
                        next[0] = Math.max(next[0] + FRAME_NANOS, System.nanoTime() - 3 * FRAME_NANOS);
                        return new short[FRAME];
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "SilentMic";
                    default: return null; // open, getDeviceName
                }
            });
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Simple Voice Chat changed its microphone code", e);
        }
    }
}

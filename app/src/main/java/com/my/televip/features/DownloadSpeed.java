package com.my.televip.features;

import com.my.televip.Class.ClassNames;
import com.my.televip.Class.ClassLoad;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.virtuals.messenger.FileLoadOperation;
import com.my.televip.virtuals.messenger.UserConfig;

public class DownloadSpeed {

    public static boolean isEnable = false;
    private static volatile long backoffUntilMs = 0L;

    /** Called when a server download rate-limit occurs; pauses boost for 60 seconds. */
    public static void triggerBackoff() {
        backoffUntilMs = System.currentTimeMillis() + 60_000L;
    }

    public static void init(){
        try {
            if (!isEnable) {
                isEnable = true;

                if (ClassLoad.getClass(ClassNames.FILE_LOAD_OPERATION) != null) {
                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.FILE_LOAD_OPERATION), AutomationResolver.resolve("FileLoadOperation", "updateParams", AutomationResolver.ResolverType.Method), new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (ConfigManager.downloadSpeed != null && ConfigManager.downloadSpeed.isEnable()
                                    && System.currentTimeMillis() >= backoffUntilMs) {
                                FileLoadOperation fileLoadOperation = new FileLoadOperation(param.thisObject);

                                int downloadChunkSizeBig = 1024 * 512;
                                int maxDownloadRequests = 8;
                                long defaultMaxFileSize = 1024L * 1024L * 2000L;
                                int maxCdnParts = (int) (defaultMaxFileSize / downloadChunkSizeBig);

                                fileLoadOperation.setDownloadChunkSizeBig(downloadChunkSizeBig);
                                fileLoadOperation.setMaxDownloadRequests(maxDownloadRequests);
                                fileLoadOperation.setMaxDownloadRequestsBig(maxDownloadRequests);
                                fileLoadOperation.setMaxCdnParts(maxCdnParts);
                                param.setResult(null);
                            }
                        }
                    });
                    // Wire rate-limit backoff when FileLoadOperation reports an error/FLOOD_WAIT.
                    Class<?> floClass = ClassLoad.getClass(ClassNames.FILE_LOAD_OPERATION);
                    for (java.lang.reflect.Method m : floClass.getDeclaredMethods()) {
                        String n = m.getName();
                        if ("onFail".equals(n) || "processRequestResult".equals(n)) {
                            HMethod.hookMethod(m, new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (ConfigManager.downloadSpeed == null || !ConfigManager.downloadSpeed.isEnable()) return;
                                    if (param.args == null) return;
                                    for (Object arg : param.args) {
                                        if (arg == null) continue;
                                        try {
                                            java.lang.reflect.Field tf = arg.getClass().getField("text");
                                            Object tv = tf.get(arg);
                                            if (tv instanceof String && ((String) tv).contains("FLOOD_WAIT")) {
                                                triggerBackoff();
                                                Logger.w("DownloadSpeed: rate-limited, backing off for 60s");
                                                return;
                                            }
                                        } catch (Throwable ignored) {
                                        }
                                    }
                                }
                            });
                        }
                    }
                }
            }
        } catch (Throwable t){
            Logger.e(t);
        }
    }

}

package io.github.daqinshihuang.sesame.hook;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import io.github.daqinshihuang.sesame.data.AppConfig;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 自定义支付宝版本号（全局开关，见 {@code AppConfig.fakeVersionEnabled}）。
 *
 * <p>把宿主（支付宝）对外暴露的 {@code PackageInfo.versionName / versionCode} 改成用户填的值：
 * hook {@code ApplicationPackageManager.getPackageInfo(String, int)} 与
 * {@code getPackageInfo(String, PackageManager.PackageInfoFlags)}（API 33+ 重载）的返回结果。
 *
 * <p>只改「包名 == 支付宝」那一个包，别的包（本模块 App、其它应用）原样返回。
 * 开关关闭 / 字段留空时不改任何字段，行为与未 hook 一致。
 *
 * <p>为什么挂在 ApplicationPackageManager 而不是 PackageManager：后者抽象类里 getPackageInfo
 * 是 abstract，没法 hook 到实现；Android 上 Context.getPackageManager() 拿到的实例就是
 * ApplicationPackageManager，宿主所有调用最终都走它的这两个重载。
 *
 * <p>@implNote 必须在本模块自己读出真实 {@code alipayVersion} 之后再挂（见 ApplicationHook.attach），
 * 这样本模块的版本判定（AlipayVersionProfile）用的仍是真实版本、适配规则不跟着伪造成旧版走。
 */
public final class FakeVersionHook {

    private static final String TAG = "FakeVersionHook";

    /** 只改这一个包的 PackageInfo */
    private static final String TARGET_PACKAGE = "com.eg.android.AlipayGphone";

    private static volatile boolean installed = false;

    private FakeVersionHook() {
    }

    /** 在 Application.attach 内、读完真实版本号之后调用；重复调用直接返回。 */
    public static synchronized void install(ClassLoader classLoader) {
        if (installed) {
            return;
        }
        installed = true;
        try {
            final Class<?> apm = classLoader.loadClass("android.app.ApplicationPackageManager");
            // getPackageInfo(String packageName, int flags) —— 各版本都有
            io.github.daqinshihuang.sesame.util.XHelpers.findAndHookMethod(apm, "getPackageInfo",
                    String.class, int.class, new io.github.daqinshihuang.sesame.util.compat.XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                String pkg = (String) param.args[0];
                                if (!TARGET_PACKAGE.equals(pkg)) {
                                    return;
                                }
                                apply((PackageInfo) param.result);
                            } catch (Throwable t) {
                                Log.printStackTrace(TAG + "#getPackageInfo(String,int)", t);
                            }
                        }
                    });
            Log.i(TAG, "已挂载 getPackageInfo(String,int)");
        } catch (Throwable t) {
            Log.printStackTrace(TAG + "#install(int)", t);
        }
        // API 33 起的 PackageInfoFlags 重载：宿主是 target 36，源码里大量走这个
        try {
            Class<?> flagsCls = Class.forName("android.content.pm.PackageManager$PackageInfoFlags");
            Class<?> apm = classLoader.loadClass("android.app.ApplicationPackageManager");
            io.github.daqinshihuang.sesame.util.XHelpers.findAndHookMethod(apm, "getPackageInfo",
                    String.class, flagsCls, new io.github.daqinshihuang.sesame.util.compat.XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                String pkg = (String) param.args[0];
                                if (!TARGET_PACKAGE.equals(pkg)) {
                                    return;
                                }
                                apply((PackageInfo) param.result);
                            } catch (Throwable t) {
                                Log.printStackTrace(TAG + "#getPackageInfo(String,Flags)", t);
                            }
                        }
                    });
            Log.i(TAG, "已挂载 getPackageInfo(String,PackageInfoFlags)");
        } catch (Throwable t) {
            // 低版本系统没有这个重载类/方法：忽略
            Log.i(TAG, "无 PackageInfoFlags 重载，跳过: " + t);
        }
    }

    /** 只在「改写结果变了」时打日志，避免宿主每帧查包信息时刷屏；配置变更后还能再打 */
    private static volatile String lastLoggedApplied = "";

    /** 按当前配置改写一个 PackageInfo 副本；未开启或两个字段都没填时什么都不做。 */
    private static void apply(PackageInfo info) {
        if (info == null) {
            return;
        }
        if (!Boolean.TRUE.equals(AppConfig.INSTANCE.getFakeVersionEnabled())) {
            return;
        }
        String name = AppConfig.INSTANCE.getFakeVersionName();
        boolean changed = false;
        if (name != null && !name.isEmpty()) {
            String trimmed = name.trim();
            if (!trimmed.isEmpty() && !trimmed.equals(info.versionName)) {
                info.versionName = trimmed;
                changed = true;
            }
        }
        Long code = AppConfig.INSTANCE.getFakeVersionCode();
        if (code != null && code > 0L) {
            try {
                info.setLongVersionCode(code);
            } catch (Throwable ignored) {
                // API 28 以下没有 setLongVersionCode：只改旧字段
            }
            //noinspection deprecation
            info.versionCode = (int) Math.min(code, Integer.MAX_VALUE);
            changed = true;
        }
        if (!changed) {
            return; // 没填值：不产生任何改动，也不要谎报「已改写」
        }
        String applied = info.versionName + "/" + longCodeOf(info);
        if (!applied.equals(lastLoggedApplied)) {
            lastLoggedApplied = applied;
            Log.i(TAG, "版本号已改写为[" + applied + "]（自定义版本号）");
        }
    }

    /** 取 long versionCode（API 28+ 才有 getLongVersionCode，低版本退回 versionCode 字段） */
    private static long longCodeOf(PackageInfo info) {
        try {
            return info.getLongVersionCode();
        } catch (Throwable ignored) {
            //noinspection deprecation
            return info.versionCode;
        }
    }
}

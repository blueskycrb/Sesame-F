package io.github.daqinshihuang.sesame.hook;

import dalvik.system.DexFile;
import io.github.daqinshihuang.sesame.util.XHelpers;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.ui.settings.WriteResultPolicy;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 支付宝小程序游戏获取 alipayminimark。
 *
 * <p>调用方式：每次上报前现取，不缓存（mark 内含时间戳，每条请求的 minimark 都不同）。
 * 经 MicroApplicationContext.findServiceByInterface 拿 Nebula 服务实例后调
 * getAlipayMiniMark(appId, version)；静态工具方法（H5HttpUtils）在页面会话未建立时
 * 只会返回 108 字符的降级值。因此这里按方法名收集所有声明 getAlipayMiniMark(String, String)
 * 的目标：静态方法直接调，实例方法经 findServiceByInterface 取服务后调，只认 88 字符为有效。
 */
public class AlipayMiniMarkHelper {
    /** nebula 在不同支付宝版本里换过包名，先按已知名试，不中再扫 dex */
    private static final String[] KNOWN_CLASSES = {
            "com.alipay.mobile.nebula.util.H5HttpUtils",
            "com.alipay.mobile.nebula.utils.H5HttpUtils",            "com.alibaba.mobile.nebula.util.H5HttpUtils",
            "com.alibaba.ariver.nebula.util.H5HttpUtils",
    };
    private static ClassLoader classLoader;
    /** 所有声明 getAlipayMiniMark(String, String) 的候选方法（静态/实例都在此列） */
    private static final List<Method> CANDIDATES = new CopyOnWriteArrayList<>();
    private static volatile boolean dexScanStarted;

    /**
     * 初始化 AlipayMiniMarkHelper
     * @param loader 应用类加载器
     */
    public static void init(ClassLoader loader) {
        classLoader = loader;
        // 注意: 此处不能用Log.record, attach阶段BaseModel可能未加载会NPE
        Log.i("AlipayMiniMarkHelper 初始化完成");
        for (String name : KNOWN_CLASSES) {
            if (addCandidate(name)) {
                Log.i("minimark 定位=" + name);
            }
        }
        // 已知类名优先入候选；命中过缓存就不再枚举整份 dex（十几万条 class 名，纯耗电）
        if (!restoreFromCache(loader)) {
            startDexScan(loader);
        }
    }

    /** 候选缓存文件名：按支付宝 dex 签名失效，换版本后自动重扫一次 */
    private static final String CACHE_FILE = "minimark_candidates.txt";

    /** 支付宝 dex 版本签名：类加载器首个 dex 的路径 + 大小 + 修改时间 */
    private static String dexSignature(ClassLoader loader) {
        try {
            Object pathList = XHelpers.getObjectField(loader, "pathList");
            Object[] dexElements = (Object[]) XHelpers.getObjectField(pathList, "dexElements");
            if (dexElements == null || dexElements.length == 0) {
                return "";
            }
            File base = (File) XHelpers.getObjectField(dexElements[0], "path");
            if (base == null) {
                return "";
            }
            return base.getAbsolutePath() + "|" + base.length() + "|" + base.lastModified();
        } catch (Throwable t) {            return "";
        }
    }

    /** 复用上次扫描结果；签名不符或没有可用候选时返回 false，由调用方走完整扫描 */
    private static boolean restoreFromCache(ClassLoader loader) {
        try {
            String signature = dexSignature(loader);
            if (signature.isEmpty()) {
                return false;
            }
            File file = new File(io.github.daqinshihuang.sesame.util.FileUtil.MAIN_DIRECTORY_FILE, CACHE_FILE);
            if (!file.exists()) {
                return false;
            }
            String text = io.github.daqinshihuang.sesame.util.FileUtil.readFromFile(file);
            if (text == null || text.trim().isEmpty()) {
                return false;
            }
            String[] lines = text.split("\n");
            if (lines.length < 2 || !signature.equals(lines[0].trim())) {
                return false;
            }
            int restored = 0;
            for (int i = 1; i < lines.length; i++) {
                String name = lines[i].trim();
                if (!name.isEmpty() && addCandidate(name)) {
                    restored++;
                }
            }
            if (restored == 0) {
                return false;
            }
            dexScanStarted = true;
            Log.i("minimark 复用缓存候选=" + restored + "（跳过 dex 扫描）");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 扫描完成后落盘，下次进程启动直接复用；失败不影响本次功能 */
    private static void saveCache(ClassLoader loader) {
        try {
            String signature = dexSignature(loader);
            if (signature.isEmpty() || CANDIDATES.isEmpty()) {
                return;
            }
            StringBuilder builder = new StringBuilder(signature).append('\n');
            java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
            for (Method method : CANDIDATES) {
                names.add(method.getDeclaringClass().getName());
            }
            for (String name : names) {
                builder.append(name).append('\n');
            }
            if (!WriteResultPolicy.isSaved(io.github.daqinshihuang.sesame.util.FileUtil.write2File(builder.toString(),
                    new File(io.github.daqinshihuang.sesame.util.FileUtil.MAIN_DIRECTORY_FILE, CACHE_FILE)))) {
                Log.err("AlipayMiniMarkHelper", WriteResultPolicy.failedText("支付宝迷你应用标记缓存"));
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 获取支付宝小程序标记。每次现取不缓存。
     *
     * <p>长度不是有效性标准：游戏类 appId 的 mark 可能为 108 且仍可用，88 只出现在
     * 阅读/救援队类 appId。mark 是否含用户身份取决于调用时序——必须先 getAuthCode
     * 建立该 appId 的授权上下文，再调本方法。
     *
     * @param appId 游戏appid
     * @param version 游戏版本号
     * @return 小程序标记字符串，失败返回空字符串     */
    public static String getAlipayMiniMark(String appId, String version) {
        for (Method method : CANDIDATES) {
            try {
                boolean isStatic = Modifier.isStatic(method.getModifiers());
                Object receiver = null;
                if (!isStatic) {
                    receiver = resolveReceiver(method.getDeclaringClass());
                    if (receiver == null) {
                        continue;
                    }
                }
                Object result = method.invoke(receiver, appId, version);
                String mark = result instanceof String ? (String) result : "";
                if (!mark.isEmpty()) {
                    Log.debug("getAlipayMiniMark appId=" + appId + " version=" + version
                            + " via=" + method.getDeclaringClass().getSimpleName()
                            + " len=" + mark.length() + " mark=" + mark);
                    return mark;
                }
            } catch (Throwable t) {
                Log.debug("getAlipayMiniMark 调用失败 " + method.getDeclaringClass().getSimpleName() + ": " + t);
                Log.debug("getAlipayMiniMark 调用失败 " + method.getDeclaringClass().getSimpleName() + ": " + t);
            }
        }
        Log.debug("getAlipayMiniMark 无可用候选 appId=" + appId);
        return "";
    }

    /** 实例方法的接收者：经支付宝框架 findServiceByInterface 取服务实例 */
    private static Object resolveReceiver(Class<?> declaringClass) {
        Object service = ApplicationHook.getServiceObject(declaringClass.getName());
        if (service != null) {
            return service;
        }
        for (Class<?> itf : declaringClass.getInterfaces()) {
            service = ApplicationHook.getServiceObject(itf.getName());
            if (service != null && declaringClass.isInstance(service)) {
                return service;
            }
        }
        return null;
    }

    private static boolean addCandidate(String className) {
        try {
            Class<?> clazz = XHelpers.findClassIfExists(className, classLoader);
            return clazz != null && addCandidate(clazz);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 收集类里所有 getAlipayMiniMark(String, String) 重载 */
    private static boolean addCandidate(Class<?> clazz) {
        boolean added = false;
        try {
            for (Method method : clazz.getDeclaredMethods()) {
                if (!"getAlipayMiniMark".equals(method.getName())) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 2 && params[0] == String.class && params[1] == String.class) {
                    method.setAccessible(true);
                    if (!CANDIDATES.contains(method)) {
                        CANDIDATES.add(method);
                        added = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return added;
    }

    /**
     * 后台按方法名遍历支付宝 dex，找出所有声明 getAlipayMiniMark 的类。
     * 只扫支付宝系包名，且不初始化类（findClassIfExists 不触发 static 块）。
     */
    private static void startDexScan(final ClassLoader loader) {
        if (dexScanStarted || loader == null) {
            return;
        }
        dexScanStarted = true;
        new Thread(() -> {
            int scanned = 0;
            try {
                Object pathList = XHelpers.getObjectField(loader, "pathList");
                Object[] dexElements = (Object[]) XHelpers.getObjectField(pathList, "dexElements");
                for (Object element : dexElements) {
                    File file;
                    try {
                        file = (File) XHelpers.getObjectField(element, "path");
                    } catch (Throwable ignored) {
                        continue;
                    }
                    if (file == null || !file.isFile()) {
                        continue;
                    }
                    DexFile dex = null;
                    try {
                        dex = new DexFile(file);
                        Enumeration<String> entries = dex.entries();
                        while (entries.hasMoreElements()) {
                            String name = entries.nextElement();
                            if (!isAlipayPackage(name)) {
                                continue;
                            }
                            scanned++;
                            if (addCandidate(name)) {
                                Log.i("minimark 扫描命中=" + name);
                            }
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        if (dex != null) {
                            try {
                                dex.close();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
                Log.i("minimark 方法名扫描完毕 scanned=" + scanned + " 候选=" + CANDIDATES.size());
                saveCache(loader);
            } catch (Throwable t) {
                Log.i("minimark 扫描失败: " + t);
            }
        }, "sesame-minimark-scan").start();
    }

    private static boolean isAlipayPackage(String name) {
        return name.startsWith("com.alipay.") || name.startsWith("com.alibaba.")
                || name.startsWith("com.ali.") || name.startsWith("com.ta.")
                || name.startsWith("com.amap.") || name.startsWith("com.uc.");
    }

    // 私有化构造方法，避免类被实例化（对应Kotlin的object单例）
    private AlipayMiniMarkHelper() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }
}

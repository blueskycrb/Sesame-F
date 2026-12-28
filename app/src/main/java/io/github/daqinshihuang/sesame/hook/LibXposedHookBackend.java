package io.github.daqinshihuang.sesame.hook;

import java.lang.reflect.Executable;
import java.lang.reflect.Member;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.daqinshihuang.sesame.util.HookExceptionFirewall;
import io.github.daqinshihuang.sesame.util.compat.HookBackend;
import io.github.daqinshihuang.sesame.util.compat.XC_MethodHook;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * 把统一 before/after 回调适配到 libxposed API 102 的拦截链（STEP 8.5 加固版，可直接替换同名文件）。
 *
 * <p>相对原版：catch 日志统一改走 {@link HookExceptionFirewall}（带环境指纹、限流、落盘），
 * 并把 originalCall 与 before/after 的异常留证口径统一。原有拦截语义保持不变：
 * <ul>
 *   <li>before 抛异常 → 忽略并 proceed 原方法；</li>
 *   <li>原方法抛异常 → 记入 param.exception 并仍执行 after，允许 after 用 setResult 补救；</li>
 *   <li>after 抛异常 → 忽略并留证，宿主原方法本身的 exception 仍原样抛出。</li>
 * </ul>
 */
public class LibXposedHookBackend implements HookBackend {

    private static final AtomicInteger HOOK_SEQ = new AtomicInteger(0);
    /** 标记当前线程正在调用原方法，避免 callOriginal 重入本 hook。 */
    private static final ThreadLocal<Boolean> IN_ORIGINAL_CALL =
            ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final XposedModule module;

    public LibXposedHookBackend(XposedModule module) {
        this.module = module;
    }

    @Override
    public XC_MethodHook.Unhook hook(Member member, XC_MethodHook callback) {
        if (!(member instanceof Executable)) {
            throw new IllegalArgumentException("libxposed 仅支持 hook 方法/构造器: " + member);
        }
        final String tag = member.getDeclaringClass().getSimpleName() + "." + member.getName();
        XposedInterface.HookHandle handle = module.hook((Executable) member)
                .setId("xh_" + HOOK_SEQ.incrementAndGet())
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept(chain -> {
                    XC_MethodHook.MethodHookParam param = new XC_MethodHook.MethodHookParam();
                    param.method = member;
                    param.thisObject = chain.getThisObject();
                    param.args = chain.getArgs().toArray();
                    param.originalCall = () -> {
                        if (!IN_ORIGINAL_CALL.get()) {
                            IN_ORIGINAL_CALL.set(true);
                            try {
                                return chain.proceed(param.args);
                            } finally {
                                IN_ORIGINAL_CALL.remove();
                            }
                        }
                        return chain.proceed(param.args);
                    };
                    try {
                        callback.callBefore(param);
                    } catch (Throwable t) {
                        HookExceptionFirewall.onCaught(tag + "#before", t);
                        return chain.proceed(param.args);
                    }
                    if (param.hasResult) {
                        return param.result;
                    }
                    try {
                        param.result = chain.proceed(param.args);
                        param.hasResult = true;
                    } catch (Throwable t) {
                        // 与原 Xposed 一致：原方法抛异常也执行 after，并允许 after 用 setResult 补救。
                        param.exception = t;
                        param.hasResult = true;
                        // 这是宿主原方法自身抛的异常，不計入「模块回调异常」计数，仅写事件时间线留证。
                        // 类加载探测失败（ClassLoader 找不到类）是宿主的正常控制流，不是稳定性信号：
                        // 逐条记录会在几十秒内写满日志单文件上限，把真正的崩溃记录挤掉
                        if (!isBenignLoadProbe(tag, t)) {
                            io.github.daqinshihuang.sesame.util.HostStabilityRecorder.recordEvent(
                                    "HOST_THROW", tag + "#proceed " + t.getClass().getSimpleName());
                        }
                    }
                    try {
                        callback.callAfter(param);
                    } catch (Throwable t) {
                        HookExceptionFirewall.onCaught(tag + "#after", t);
                    }
                    if (param.exception != null) {
                        throw param.exception;
                    }
                    return param.result;
                });
        return handle::unhook;
    }

    /** 类加载探测失败属正常控制流：宿主大量用 try/catch ClassNotFoundException 判断可选类是否存在 */
    private static boolean isBenignLoadProbe(String tag, Throwable t) {
        return (t instanceof ClassNotFoundException || t instanceof NoClassDefFoundError)
                && tag != null && tag.startsWith("ClassLoader.");
    }
}

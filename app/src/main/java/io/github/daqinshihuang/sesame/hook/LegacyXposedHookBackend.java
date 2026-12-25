package io.github.daqinshihuang.sesame.hook;

import java.lang.reflect.Member;

import io.github.daqinshihuang.sesame.util.HookExceptionFirewall;
import io.github.daqinshihuang.sesame.util.compat.HookBackend;
import io.github.daqinshihuang.sesame.util.compat.XC_MethodHook;

/**
 * 把统一 before/after 回调适配到传统 Xposed API 82~93（STEP 8.5 加固版，可直接替换同名文件）。
 *
 * <p>相对原版的关键改动：把 {@code callback.callBefore/callAfter} 纳入
 * {@link HookExceptionFirewall}，模块回调异常绝不冒泡到宿主；
 * <ul>
 *   <li>before 抛异常 → 忽略并留证，宿主原方法正常执行；</li>
 *   <li>after 抛异常 → 忽略并留证，<b>保留宿主原方法本身的 exception</b>，不误吞宿主异常。</li>
 * </ul>
 */
public class LegacyXposedHookBackend implements HookBackend {

    @Override
    public XC_MethodHook.Unhook hook(Member member, XC_MethodHook callback) {
        final String tag = member == null ? "unknown" : member.getDeclaringClass().getSimpleName()
                + "." + member.getName();
        de.robv.android.xposed.XC_MethodHook.Unhook unhook =
                de.robv.android.xposed.XposedBridge.hookMethod(member,
                        new de.robv.android.xposed.XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                                XC_MethodHook.MethodHookParam p = createParam(member, param);
                                try {
                                    callback.callBefore(p);
                                } catch (Throwable t) {
                                    // 模块异常绝不 setThrowable 给宿主，交还原方法正常走
                                    HookExceptionFirewall.onCaught(tag + "#before", t);
                                    return;
                                }
                                applyResult(param, p);
                            }

                            @Override
                            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                                XC_MethodHook.MethodHookParam p = createParam(member, param);
                                p.result = param.getResult();
                                p.hasResult = true;
                                p.exception = param.getThrowable();
                                try {
                                    callback.callAfter(p);
                                } catch (Throwable t) {
                                    // 只留证，不覆盖宿主原方法已有的 exception/result
                                    HookExceptionFirewall.onCaught(tag + "#after", t);
                                    return;
                                }
                                applyResult(param, p);
                            }
                        });
        return unhook::unhook;
    }

    private static XC_MethodHook.MethodHookParam createParam(
            Member member, de.robv.android.xposed.XC_MethodHook.MethodHookParam param) {
        XC_MethodHook.MethodHookParam p = new XC_MethodHook.MethodHookParam();
        p.method = member;
        p.thisObject = param.thisObject;
        p.args = param.args;
        p.originalCall = () -> de.robv.android.xposed.XposedBridge
                .invokeOriginalMethod(member, p.thisObject, p.args);
        return p;
    }

    private static void applyResult(de.robv.android.xposed.XC_MethodHook.MethodHookParam target,
                                    XC_MethodHook.MethodHookParam source) {
        if (source.hasThrowable()) {
            target.setThrowable(source.getThrowable());
        } else if (source.hasResult) {
            target.setResult(source.result);
        }
    }
}

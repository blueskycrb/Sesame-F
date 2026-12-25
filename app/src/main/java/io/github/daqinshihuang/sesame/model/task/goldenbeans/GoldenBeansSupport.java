package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;

import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.util.Log;

/** 金豆夺宝的通用解析与辅助方法：响应判定、失败文案、奖励数量、递归查找、间隔休眠 */
public final class GoldenBeansSupport {

    /** 模块日志标签 */
    public static final String TAG = "金豆夺宝";

    private GoldenBeansSupport() {
    }

    /** 布尔配置是否开启（null 视为关闭） */
    public static boolean enabled(BooleanModelField field) {
        return field != null && Boolean.TRUE.equals(field.getValue());
    }

    /** 解析服务端响应字符串，失败返回 null */
    public static JSONObject parse(String response) {
        if (response == null || response.isEmpty()) {
            return null;
        }
        try {
            return new JSONObject(response);
        } catch (Exception e) {
            Log.goldenBeans("金豆夺宝响应解析失败：" + response);
            return null;
        }
    }

    /** 成功判定，兼容 success / resultCode / code 三种返回契约 */
    public static boolean ok(JSONObject jo) {
        if (jo == null) {
            return false;
        }
        if (jo.optBoolean("success", false)) {
            return true;
        }
        String resultCode = jo.optString("resultCode", "");
        if ("100".equals(resultCode) || "SUCCESS".equals(resultCode)) {
            return true;
        }
        return "100000000".equals(jo.optString("code", ""));
    }

    /** 提取失败原因，无任何文案字段时回退为原始响应 */
    public static String describe(JSONObject jo) {
        if (jo == null) {
            return "EMPTY";
        }
        String message = jo.optString("desc", "");
        if (message.isEmpty()) {
            message = jo.optString("resultDesc", "");
        }
        if (message.isEmpty()) {
            message = jo.optString("errorMessage", "");
        }
        if (message.isEmpty()) {
            message = jo.optString("memo", "");
        }
        return message.isEmpty() ? jo.toString() : message;
    }

    /** 从响应中提取奖励数量，兼容不同接口的字段命名 */
    public static int awardCount(JSONObject response) {
        if (response == null) {
            return 0;
        }
        int count = response.optInt("awardCount", 0);
        if (count <= 0) {
            count = response.optInt("beanCount", 0);
        }
        if (count <= 0) {
            count = response.optInt("beanDelta", 0);
        }
        if (count <= 0) {
            count = response.optInt("count", 0);
        }
        return count;
    }

    /** 奖励文案：#获得[N豆]；响应中没有数量时返回空串 */
    public static String awardText(JSONObject response) {
        int count = awardCount(response);
        return count > 0 ? "#获得[" + count + "豆]" : "";
    }

    /** 服务端是否已确认今日签到 */
    public static boolean todaySigned(JSONObject jo) {
        if (jo == null) {
            return false;
        }
        JSONObject signInfo = jo.optJSONObject("signInfo");
        if (signInfo == null) {
            return false;
        }
        if (signInfo.optBoolean("todaySigned", false)) {
            return true;
        }
        JSONArray signList = signInfo.optJSONArray("signList");
        if (signList == null) {
            return false;
        }
        for (int i = 0; i < signList.length(); i++) {
            JSONObject sign = signList.optJSONObject(i);
            if (sign != null && sign.optBoolean("today", false) && sign.optBoolean("signed", false)) {
                return true;
            }
        }
        return false;
    }

    /** 在任意层级的响应结构中查找首个指定 key 的对象 */
    public static JSONObject findObject(Object source, String targetKey) {
        if (source instanceof JSONObject) {
            JSONObject obj = (JSONObject) source;
            JSONObject direct = obj.optJSONObject(targetKey);
            if (direct != null) {
                return direct;
            }
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                JSONObject result = findObject(obj.opt(keys.next()), targetKey);
                if (result != null) {
                    return result;
                }
            }
        } else if (source instanceof JSONArray) {
            JSONArray array = (JSONArray) source;
            for (int i = 0; i < array.length(); i++) {
                JSONObject result = findObject(array.opt(i), targetKey);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    /** 从 ~ 分隔的 tracer 串中取出指定字段的值 */
    public static String tracerField(String tracer, String field) {
        if (tracer == null || tracer.isEmpty()) {
            return "";
        }
        for (String part : tracer.split("~")) {
            if (part.startsWith(field + ":")) {
                return part.substring(field.length() + 1);
            }
        }
        return "";
    }

    /** 按操作间隔休眠：走统一请求闸门节拍（最小间隔 + 抖动），并补足用户配置的更大间隔 */
    public static void pause(int interval) {
        GoldenBeansRequestGate.pause(interval);
    }

    // ===== 每日标记：统一按北京时间业务日隔离 =====
    /** 读取当日标记（tag 自动加北京业务日后缀） */
    public static boolean hasFlagToday(String tag) {
        return io.github.daqinshihuang.sesame.util.Status.hasFlagToday(
                GoldenBeansClock.dayScoped(tag, System.currentTimeMillis()));
    }

    /** 写入当日标记（tag 自动加北京业务日后缀） */
    public static void flagToday(String tag) {
        io.github.daqinshihuang.sesame.util.Status.flagToday(
                GoldenBeansClock.dayScoped(tag, System.currentTimeMillis()));
    }

    /** 读取当日整型额度（tag 自动加北京业务日后缀） */
    public static int getIntFlagToday(String tag) {
        String scoped = GoldenBeansClock.dayScoped(tag, System.currentTimeMillis());
        // 先按当前账号对齐一次：Status.getIntFlagToday 读取前不会 ensureLoadedForCurrentUid
        io.github.daqinshihuang.sesame.util.Status.hasFlagToday(scoped);
        return io.github.daqinshihuang.sesame.util.Status.getIntFlagToday(scoped);
    }

    /** 写入当日整型额度（tag 自动加北京业务日后缀） */
    public static void setIntFlagToday(String tag, int value) {
        io.github.daqinshihuang.sesame.util.Status.setIntFlagToday(
                GoldenBeansClock.dayScoped(tag, System.currentTimeMillis()), value);
    }

    // ===== 轮内快照缓存 =====
    /** 进程内共享快照缓存：同一轮里主页/乐园/商城各只拉一次 */
    private static final GoldenBeansHomeCache HOME_CACHE = new GoldenBeansHomeCache();

    public static GoldenBeansHomeCache homeCache() {
        return HOME_CACHE;
    }

    /** 入口对应的主页快照槽位 */
    public static String homeKey(GoldenBeansEntry entry) {
        return entry == GoldenBeansEntry.ALCHEMY
                ? GoldenBeansHomeCache.KEY_HOME_ALCHEMY
                : GoldenBeansHomeCache.KEY_HOME_FARM;
    }

    /** 按入口取主页快照：同轮内命中缓存，失败/空不写缓存 */
    public static JSONObject cachedHome(GoldenBeansEntry entry) {
        if (entry == null) {
            return null;
        }
        String raw = HOME_CACHE.get(homeKey(entry), () -> {
            try {
                return goldenbeansRpcCall.homeOf(entry.bizType, entry.source);
            } catch (Throwable th) {
                return null;
            }
        }, System.currentTimeMillis());
        return parse(raw);
    }

    /** 主页相关写操作后失效：主页 + 金豆罐余额 */
    public static void invalidateHome(GoldenBeansEntry entry) {
        if (entry != null) {
            HOME_CACHE.invalidate(homeKey(entry));
            HOME_CACHE.invalidate(GoldenBeansHomeCache.KEY_JAR_COUNT);
        }
    }

    /** 乐园游戏与权益列表快照（同轮内只拉一次） */
    public static String cachedGameList() {
        return HOME_CACHE.get(GoldenBeansHomeCache.KEY_GAME_LIST, () -> {
            try {
                return goldenbeansRpcCall.fetchGameList();
            } catch (Throwable th) {
                return null;
            }
        }, System.currentTimeMillis());
    }

    /** 抽奖/上报后失效乐园列表（下一轮必须看到服务端最新状态） */
    public static void invalidateGameList() {
        HOME_CACHE.invalidate(GoldenBeansHomeCache.KEY_GAME_LIST);
    }

    /** 商城商品列表快照 */
    public static String cachedMallItems(int startIndex, int pageSize) {
        return HOME_CACHE.get(GoldenBeansHomeCache.KEY_MALL_ITEMS, () -> {
            try {
                return goldenbeansRpcCall.mallItems(startIndex, pageSize);
            } catch (Throwable th) {
                return null;
            }
        }, System.currentTimeMillis());
    }
}

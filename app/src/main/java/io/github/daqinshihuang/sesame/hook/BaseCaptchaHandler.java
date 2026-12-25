package io.github.daqinshihuang.sesame.hook;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.res.Resources;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import java.util.Random;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.RandomUtil;

/**
 * 验证码处理程序的基类，提供处理滑动验证码的通用逻辑。
 * 该类专门用于处理目标应用验证页面上的滑动验证码。
 * <p>**执行线程**：由 {@link SimplePageManager} 投递到它的验证码工作线程执行——处理过程中有视图遍历
 * 与"等界面稳定"的 {@code Thread.sleep}，放在主线程会把宿主界面拖到无响应（这正是历史问题所在）。
 * 需要碰 UI 的动作只有派发手势，那部分由 {@link MotionEventSimulator} 自己 post 到主线程。
 */
public abstract class BaseCaptchaHandler {
    private static final String TAG = "CaptchaHandler";
    
    // 滑动参数配置
    private static final int SLIDE_START_OFFSET = 25; // 滑动起始位置偏移量（像素）
    private static final int SLIDE_END_MARGIN = 20;   // 滑动结束位置距离右侧的边距（像素）
    private static final long SLIDE_DURATION_MIN = 500L; // 最小滑动持续时间
    private static final long SLIDE_DURATION_MAX = 600L; // 最大滑动持续时间
    
    // 滑动后延迟检查是否成功
    private static final long POST_SLIDE_CHECK_DELAY_MS = 500L;
    
    /** 文案候选：不同支付宝版本/皮肤的提示语不同，个别版本只把文案放进 content-desc */
    private static final String[][] SLIDE_VERIFY_CANDIDATES = {
            {"TextView", "text", "向右滑动验证"},
            {"TextView", "text", "滑动验证"},
            {"TextView", "text", "拖动滑块"},
            {"TextView", "text", "向右拖动"},
            {"TextView", "text", "按住滑块"},
            {"TextView", "text", "拖动到最右"},
            {"TextView", "content-desc", "滑动验证"},
            {"View", "content-desc", "滑动验证"},
            {"View", "content-desc", "拖动滑块"},
            {"View", "content-desc", "按住滑块"},
    };
    /** 没有滑块文案时，用明确的验证提示识别“疑似验证页”；普通首页不包含这些锚点。 */
    private static final String[] CAPTCHA_PAGE_ANCHORS = {
            "请进行验证",
            "请完成安全验证",
            "拖动完成验证",
    };
    /** 「未找到滑动验证文本」这条日志每 500ms 会跑一次，限流到 30 秒一条，别把日志刷满 */
    private static volatile long lastSlideMissingLogAt = 0L;
    private static final long SLIDE_MISSING_LOG_INTERVAL_MS = 30_000L;
    
    // 并发控制，防止多个处理程序同时运行
    private static final Lock captchaProcessingMutex = new ReentrantLock();
    private static final Random random = new Random();
    
    /**
     * 获取在 DataStore 中存储滑动路径的键。
     * @return 用于存储滑动路径的键。
     */
    protected abstract String getSlidePathKey();
    
    /**
     * 先区分普通页面与疑似验证页。没有任何验证特征时直接结束处理链，
     * 不再把首页的“未找到滑块”当成失败连续重试。
     */
    public boolean isApplicable(Activity activity, SimpleViewImage root) {
        if (findSlideText(root, false) != null) {
            return true;
        }
        // 只有明确文案才算滑块页。普通弹窗、权限框也会多出候选窗口，
        // 不能只凭窗口数量进入验证处理，否则首页弹窗也会被报成「未找到滑动验证」。
        return hasCaptchaPageAnchor(root);
    }

    /**
     * 处理当前 Activity 中的验证码。
     * @param activity 当前 Activity 实例。
     * @param root 根视图图像。
     * @return 如果验证码处理成功返回 true，否则返回 false。
     */
    public boolean handleActivity(Activity activity, SimpleViewImage root) {
        try {
            return handleSlideCaptcha(activity, root);
        } catch (Exception e) {
            Log.record("滑动验证⚠️处理验证码页面时发生异常: " + e);
            return false;
        }
    }
    
    @SuppressLint("SuspiciousIndentation")
    private boolean handleSlideCaptcha(Activity activity, SimpleViewImage activityRoot) {
        if (!captchaProcessingMutex.tryLock()) {
            return true; // 返回 true 告知上层已处理，避免重试
        }
        try {
            SimpleViewImage slideText = findSlideText(activityRoot, true);
            if (slideText == null) {
                return false; // 未找到关键视图，返回 false 让其他处理器尝试
            }
            Log.record("滑动验证⚠️发现滑动验证文本:" + slideText.getText()+"");
            try {
                Thread.sleep(500L); // 等待界面稳定
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                Log.record("滑动验证⚠️等待界面稳定时被中断: " + e);
                return false;
            }
            // 执行滑动验证
            return performSlideAndVerify(activity, slideText, activityRoot);
        } catch (Exception e) {
            Log.record("滑动验证⚠️处理滑动验证码时发生错误: " + e);
            return false;
        } finally {
            captchaProcessingMutex.unlock();
        }
    }
    
    /**
     * 执行滑动操作并验证结果。
     * @param activity 当前的 Activity。
     * @param slideTextView "向右滑动验证"文本的视图图像，作为查找滑块的锚点。
     * @return 如果验证码成功解除返回 true，否则返回 false。
     */
    private boolean performSlideAndVerify(
            Activity activity,
            SimpleViewImage slideTextView,
            SimpleViewImage activityRoot
    ) {
        View sliderView = ViewHierarchyAnalyzer.findActualSliderView(slideTextView);
        if (sliderView == null) {
            Log.record("滑动验证⚠️未能找到可操作的滑块视图，滑动无法执行。");
            return false;
        }
        
        // 计算滑动坐标
        SlideCoordinates coordinates = calculateSlideCoordinates(activity, sliderView);
        if (coordinates == null) {
            Log.record("滑动验证⚠️计算滑动坐标失败，滑动无法执行。");
            return false;
        }
        
        // 随机化滑动持续时间，模拟更自然的行为
        // （原写法参数是反的：nextLong(max, min+1) 因 min>=max 直接返回 min，于是时长恒定 600ms，
        //   "随机化"从未生效）
        long slideDuration = RandomUtil.nextLong(SLIDE_DURATION_MIN, SLIDE_DURATION_MAX + 1);
        
        // 执行滑动
        MotionEventSimulator.simulateSwipe(
                sliderView,
                coordinates.getStartX(),
                coordinates.getStartY(),
                coordinates.getEndX(),
                coordinates.getEndY(),
                slideDuration
        );
        
        // 滑动是 post 到主线程、按步骤延迟执行的（见 MotionEventSimulator：不再 sleep 阻塞主线程），
        // 所以这里必须等手势**跑完**再判断结果：原实现只等 500ms，那时滑动事件还排在主线程队列里，
        // "验证码文本是否消失"必然判为"没消失" → 每次都判失败，把重试次数跑满。
        try {
            Thread.sleep(slideDuration + POST_SLIDE_CHECK_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Log.record("滑动验证⚠️滑动后等待检查时被中断:" + e);
            return false;
        }
        
        if (checkCaptchaTextGone(activityRoot)) {
            return true;
        } else {
            return false;
        }
    }
    
    /**
     * 计算滑动验证码的坐标参数。
     *
     * @param activity 当前Activity，用于获取屏幕信息
     * @param sliderView 滑块视图
     * @return 包含(startX, startY, endX, endY)的四元组，如果计算失败返回null
     */
    private SlideCoordinates calculateSlideCoordinates(Activity activity, View sliderView) {
        // 获取滑动区域的整体容器（滑块的父容器）
        ViewGroup slideContainer = (sliderView.getParent() instanceof ViewGroup) ? (ViewGroup) sliderView.getParent() : null;
        if (slideContainer == null) {
            return null;
        }
        
        // 获取屏幕尺寸信息
        Resources resources = activity.getResources();
        DisplayMetrics displayMetrics = resources.getDisplayMetrics();
        int screenWidth = displayMetrics.widthPixels;
        int screenHeight = displayMetrics.heightPixels;
        
        // 计算滑动区域的边界
        int[] containerLocation = new int[2];
        slideContainer.getLocationOnScreen(containerLocation);
        int containerX = containerLocation[0];
        int containerY = containerLocation[1];
        int containerWidth = slideContainer.getWidth();
        int containerHeight = slideContainer.getHeight();
        
        // 计算滑块位置
        int[] sliderLocation = new int[2];
        sliderView.getLocationOnScreen(sliderLocation);
        int sliderX = sliderLocation[0];
        int sliderY = sliderLocation[1];
        int sliderWidth = sliderView.getWidth();
        int sliderHeight = sliderView.getHeight();
        
        // 计算滑动起点（滑块中心稍微偏右，模拟手指按住滑块）
        int startXOffset = random.nextInt(7) - 3; // -3 到 3
        float startX = sliderX + sliderWidth / 2f + SLIDE_START_OFFSET + startXOffset;
        int startYOffset = random.nextInt(5) - 2; // -2 到 2
        float startY = sliderY + sliderHeight / 2f + startYOffset;
        
        // 计算滑动终点
        int containerRightEdge = containerX + containerWidth;
        float maxEndX = screenWidth - 50f; // 距离屏幕右边缘50像素
        
        // 计算理想的滑动终点（容器右端减去边距）
        int endXOffset = random.nextInt(11) - 5; // -5 到 5
        float endX = containerRightEdge - SLIDE_END_MARGIN + endXOffset;
        
        // 确保滑动终点不超过屏幕边界
        if (endX > maxEndX) {
            endX = maxEndX;
            Log.record("滑动验证⚠️调整滑动终点以适配屏幕边界");
        }
        
        // 确保滑动距离足够（至少滑块宽度的1.5倍）
        float minSlideDistance = sliderWidth * 1.5f;
        float actualSlideDistance = endX - startX;
        if (actualSlideDistance < minSlideDistance) {
            int minDistanceOffset = random.nextInt(7) - 3; // -3 到 3
            endX = startX + minSlideDistance + minDistanceOffset;
        }
        
        float endY = startY; // 保持水平滑动
        /*
        // 输出详细的调试信息
        Log.record("屏幕信息⚠️尺寸=" + screenWidth + "x" + screenHeight);
        Log.record("滑动区域信息: 容器位置=[" + containerX + "," + containerY + "], 尺寸=" + containerWidth + "x" + containerHeight);
        Log.record("滑块信息: 位置=[" + sliderX + "," + sliderY + "], 尺寸=" + sliderWidth + "x" + sliderHeight);
        Log.record("计算结果: 起点=[" + startX + "," + startY + "], 终点=[" + endX + "," + endY + "], 滑动距离=" + (endX - startX) + "px");
        */
        // 说明：这里原先把坐标拼成 "input swipe ..." 命令交给（已注释掉的）广播去执行，
        // 但该命令从未被使用——真正的手势由 MotionEventSimulator 在主线程派发。死代码，已删。
        return new SlideCoordinates(startX, startY, endX, endY);
    }
    
    /**
     * 检查验证码验证文本是否已从视图中消失。
     * @return 如果文本已消失返回 true，如果仍然存在返回 false。
     */
    private boolean checkCaptchaTextGone(SimpleViewImage activityRoot) {
        return findSlideText(activityRoot, false) == null;
    }
    
    /** 查找明确的验证提示；无命中时不输出正式日志，避免普通首页刷“未找到”。 */
    private boolean hasCaptchaPageAnchor(SimpleViewImage activityRoot) {
        for (String anchor : CAPTCHA_PAGE_ANCHORS) {
            for (String type : new String[]{"TextView", "View"}) {
                for (String attribute : new String[]{"text", "content-desc"}) {
                    String xpath = "//" + type + "[contains(@" + attribute + ",'" + anchor + "')]";
                    try {
                        if (SimplePageManager.tryGetTopView(xpath) != null) {
                            return true;
                        }
                        if (activityRoot != null && !SimpleXpathParser.evaluate(activityRoot, xpath).isEmpty()) {
                            return true;
                        }
                    } catch (Throwable ignored) {
                        // 单个锚点识别失败不影响其他锚点，也不能因此把普通页面标成验证失败。
                    }
                }
            }
        }
        return false;
    }

    /**
     * 先查 Dialog/WindowManager 顶层窗口，再回退到 SimplePageManager 传入的 Activity 根视图。
     * 滑动后的消失检查必须走同一组候选，否则原先只在 Activity 根里的文本会被误判为一直存在。
     */
    private SimpleViewImage findSlideText(SimpleViewImage activityRoot, boolean logMissing) {
        int candidateWindowCount = -1;
        try {
            candidateWindowCount = SimplePageManager.getCandidateWindowCount();
        } catch (Throwable ignored) {
            // 取不到窗口数不影响查找
        }
        // 逐个文案候选尝试：老版本是「向右滑动验证」，新版本/皮肤可能换成「拖动滑块」等说法，
        // 只认一条文案时就会一直「未找到滑动验证文本」，用户侧表现为滑动验证根本不动
        for (String[] candidate : SLIDE_VERIFY_CANDIDATES) {
            String xpath = "//" + candidate[0] + "[contains(@" + candidate[1]
                    + ",'" + candidate[2] + "')]";
            try {
                SimpleViewImage match = SimplePageManager.tryGetTopView(xpath);
                if (looksLikeSlideText(match)) {
                    return match;
                }
            } catch (Exception e) {
                Log.record("滑动验证⚠️查找顶层验证码文本失败:" + e);
            }
            if (activityRoot != null) {
                try {
                    java.util.List<SimpleViewImage> results =
                            SimpleXpathParser.evaluate(activityRoot, xpath);
                    for (SimpleViewImage result : results) {
                        // 解析器退化时会返回整组视图，这里按真实文案再筛一遍
                        if (looksLikeSlideText(result)) {
                            return result;
                        }
                    }
                } catch (Exception e) {
                    Log.record("滑动验证⚠️回退 Activity 根视图查找验证码文本失败:" + e);
                }
            }
        }
        if (logMissing) {
            long now = System.currentTimeMillis();
            if (now - lastSlideMissingLogAt >= SLIDE_MISSING_LOG_INTERVAL_MS) {
                lastSlideMissingLogAt = now;
                // 这是排查验证识别问题的诊断信息，普通页面扫不到滑块文案属正常，
                // 写运行日志只会刷屏，降为 debug（仍保留 30 秒限流）
                Log.debug("滑动验证⚠️未找到滑动验证文本，候选窗口数=" + candidateWindowCount
                        + "，Activity根视图可用=" + (activityRoot != null)
                        + describeSlideTexts(activityRoot));
            }
        }
        return null;
    }

    /**
     * 命中的节点是否真的是滑块提示文案。
     * <p>网页标题、站点说明这类短文本也带 content-desc，一旦查询退化就会被当成验证锚点，
     * 结果是在普通页面上反复「找到验证文本 → 找不到滑块 → 重试」。这里按关键词和长度再卡一道。
     */
    private static boolean looksLikeSlideText(SimpleViewImage node) {
        if (node == null) {
            return false;
        }
        String text = node.getText();
        if (text == null) {
            return false;
        }
        String trimmed = text.trim();
        // 真实提示语都很短（如「向右滑动验证」「请按住滑块拖动到最右」），过长的直接排除
        if (trimmed.isEmpty() || trimmed.length() > 20) {
            return false;
        }
        return trimmed.contains("滑动") || trimmed.contains("拖动") || trimmed.contains("滑块");
    }

    /**
     * 失败诊断：把根视图里含「滑/拖/验证」的短文本打出来，下一次就能直接对着真实文案补候选。
     * 只取含关键词的短文本，避免把页面上的账号等信息写进日志。
     */
    private String describeSlideTexts(SimpleViewImage activityRoot) {
        if (activityRoot == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try {
            for (String keyword : new String[]{"滑", "拖", "验证"}) {
                java.util.List<SimpleViewImage> hits =
                        SimpleXpathParser.evaluate(activityRoot,
                                "//TextView[contains(@text,'" + keyword + "')]");
                for (SimpleViewImage hit : hits) {
                    String text = hit == null ? null : hit.getText();
                    if (text == null || text.isEmpty() || text.length() > 30) {
                        continue;
                    }
                    if (sb.indexOf(text) >= 0) {
                        continue;
                    }
                    sb.append("[").append(text).append("]");
                }
            }
        } catch (Throwable ignored) {
            return "";
        }
        return sb.length() == 0 ? "" : "，候选文案=" + sb;
    }
}
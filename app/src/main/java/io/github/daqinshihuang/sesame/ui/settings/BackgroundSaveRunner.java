package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 后台静默保存的单飞协调器。
 *
 * <p>三级字段页在 onPause 时把整份配置的序列化、备份与写盘下沉到后台线程。若上一轮还没写完又来了新的
 * 保存请求（连续切页、旋转、返回），不能直接并发再起一条写盘线程，而是标记一次「待重跑」，
 * 等在跑的那轮结束后由 UI 线程补跑一轮：既保证串行写，也不会丢掉最后一笔改动。
 */
public final class BackgroundSaveRunner {

    private boolean running;
    private boolean rerun;
    private int rounds;

    /** 尝试开一轮；已有轮次在跑时只登记待重跑并返回 false。 */
    public synchronized boolean begin() {
        if (running) {
            rerun = true;
            return false;
        }
        running = true;
        rounds++;
        return true;
    }

    /** 结束当前轮；返回 true 表示期间又有请求进来，需要补跑一轮。 */
    public synchronized boolean end() {
        running = false;
        if (rerun) {
            rerun = false;
            return true;
        }
        return false;
    }

    public synchronized boolean isRunning() {
        return running;
    }

    public synchronized boolean hasRerun() {
        return rerun;
    }

    /** 已开跑的轮数（含补跑），用于观测与测试。 */
    public synchronized int rounds() {
        return rounds;
    }

    public synchronized void reset() {
        running = false;
        rerun = false;
        rounds = 0;
    }
}

package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LoadPoliciesTest {

    @Test
    public void skipRebuildOnlyWhenComplete() {
        assertTrue(ConfigLoadPolicy.shouldSkipModelRebuild(true, 10, 10));
        assertFalse(ConfigLoadPolicy.shouldSkipModelRebuild(false, 10, 10));
        assertFalse(ConfigLoadPolicy.shouldSkipModelRebuild(true, 9, 10));
        assertFalse(ConfigLoadPolicy.shouldSkipModelRebuild(true, 0, 0));
        assertEquals("正在加载配置…", ConfigLoadPolicy.loadingText());
        assertEquals("配置加载失败，请返回重试", ConfigLoadPolicy.loadFailedText());
    }

    @Test
    public void importSummaryRejectsEmptyButAcceptsNormal() {
        assertTrue(ImportSummaryPolicy.shouldReject(0, 0));
        assertTrue(ImportSummaryPolicy.shouldReject(3, 0));
        assertFalse(ImportSummaryPolicy.shouldReject(3, 120));
        assertEquals("配置里没有任何字段，已取消导入", ImportSummaryPolicy.emptyRejectText());
        assertEquals("配置包含 3 个模型、120 个字段", ImportSummaryPolicy.summary(3, 120));
        assertEquals("导入成功（配置包含 3 个模型、120 个字段），正在支付宝中生效",
                ImportSummaryPolicy.acceptedText(ImportSummaryPolicy.summary(3, 120)));
    }
}

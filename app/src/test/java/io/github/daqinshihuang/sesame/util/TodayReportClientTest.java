package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TodayReportClientTest {

    @Test
    public void legacyDoneRecordDefaultsToEnabled() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse(
                "{\"modules\":[{\"name\":\"庄园\",\"state\":\"done\"}]}");

        assertTrue(report.modules.get(0).enabled);
    }

    @Test
    public void legacyDisabledSkipRemainsDisabled() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse(
                "{\"modules\":[{\"name\":\"庄园\",\"state\":\"skipped\",\"reason\":\"未开启\"}]}");

        assertFalse(report.modules.get(0).enabled);
    }

    @Test
    public void structuredTotalsDetailsAndSnapshotsAreParsed() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse("{\"uid\":\"u1\",\"modules\":[{"
                + "\"name\":\"森林\",\"state\":\"done\","
                + "\"totals\":[{\"label\":\"收取能量\",\"value\":88,\"unit\":\"g\"}],"
                + "\"details\":[{\"kind\":\"actual\",\"text\":\"好友A实收88g\"},"
                + "{\"kind\":\"estimate\",\"text\":\"页面预计100g\"}],"
                + "\"snapshots\":{\"能量余额\":\"208g\"}}]}");

        TodayReportClient.Module module = report.modules.get(0);
        assertEquals("u1", report.uid);
        assertEquals(1, module.totals.size());
        assertEquals("收取能量", module.totals.get(0).label);
        assertEquals(88L, module.totals.get(0).value);
        assertEquals("g", module.totals.get(0).unit);
        assertEquals(2, module.details.size());
        assertEquals("estimate", module.details.get(1).kind);
        assertEquals("208g", module.snapshots.get("能量余额"));
    }

    @Test
    public void legacyRecordHasEmptyStructuredFields() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse(
                "{\"modules\":[{\"name\":\"农场\",\"state\":\"done\"}]}");

        TodayReportClient.Module module = report.modules.get(0);
        assertTrue(module.totals.isEmpty());
        assertTrue(module.details.isEmpty());
        assertTrue(module.snapshots.isEmpty());
    }

    @Test
    public void explicitEnabledStateIsPreserved() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse(
                "{\"modules\":[{\"name\":\"庄园\",\"state\":\"done\",\"enabled\":false}]}");

        assertFalse(report.modules.get(0).enabled);
    }

    @Test
    public void moduleStatsAreParsed() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse("{\"moduleStats\":[{"
                + "\"name\":\"蚂蚁庄园\",\"runs\":2,\"done\":1,\"failed\":1,\"cancelled\":0,"
                + "\"restricted\":1,\"risk\":3,\"totalMs\":1200,\"maxMs\":1000,\"avgMs\":600}]}");

        assertEquals(1, report.moduleStats.size());
        TodayReportClient.ModuleStat stat = report.moduleStats.get(0);
        assertEquals("蚂蚁庄园", stat.name);
        assertEquals(2, stat.runs);
        assertEquals(1, stat.failed);
        assertEquals(1, stat.restricted);
        assertEquals(3, stat.risk);
        assertEquals(1200L, stat.totalMs);
        assertEquals(600L, stat.avgMs);
    }

    @Test
    public void legacySnapshotHasEmptyModuleStats() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse("{\"modules\":[]}");

        assertTrue(report.moduleStats.isEmpty());
    }
}

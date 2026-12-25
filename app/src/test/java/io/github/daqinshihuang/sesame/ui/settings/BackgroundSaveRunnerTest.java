package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class BackgroundSaveRunnerTest {

    private BackgroundSaveRunner runner;

    @Before
    public void setUp() {
        runner = new BackgroundSaveRunner();
    }

    @Test
    public void firstBeginStartsARound() {
        assertTrue(runner.begin());
        assertTrue(runner.isRunning());
        assertFalse(runner.hasRerun());
        assertEquals(1, runner.rounds());
    }

    @Test
    public void secondBeginMarksPendingRerun() {
        assertTrue(runner.begin());
        assertFalse(runner.begin());
        assertFalse(runner.begin());
        assertTrue(runner.hasRerun());
        assertEquals(1, runner.rounds());
    }

    @Test
    public void endReportsRerunOnceThenClears() {
        runner.begin();
        runner.begin();
        assertTrue(runner.end());
        assertFalse(runner.isRunning());
        assertFalse(runner.hasRerun());
        assertFalse(runner.end());
    }

    @Test
    public void rerunRoundStartsAgainAndCounts() {
        runner.begin();
        runner.begin();
        assertTrue(runner.end());
        assertTrue(runner.begin());
        assertEquals(2, runner.rounds());
        assertFalse(runner.end());
        assertEquals(2, runner.rounds());
    }

    @Test
    public void resetClearsEverything() {
        runner.begin();
        runner.begin();
        runner.reset();
        assertFalse(runner.isRunning());
        assertFalse(runner.hasRerun());
        assertEquals(0, runner.rounds());
        assertTrue(runner.begin());
    }
}

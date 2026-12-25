package io.github.daqinshihuang.sesame.model.task.antOrchard;

import static org.junit.Assert.assertEquals;

import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class AntOrchardSpreadStateTest {

    @Before
    public void setUp() throws Exception {
        Field date = AntOrchard.class.getDeclaredField("spreadStatDate");
        date.setAccessible(true);
        date.set(null, "");
        AntOrchard.setFertilizerProgress(12345);
    }

    @Test
    public void newDayResetPreservesProgressReadAfterAccountSwitch() throws Exception {
        Method reset = AntOrchard.class.getDeclaredMethod("resetSpreadStatIfNewDay");
        reset.setAccessible(true);
        reset.invoke(null);

        assertEquals(12345, AntOrchard.getFertilizerProgress());
    }
}

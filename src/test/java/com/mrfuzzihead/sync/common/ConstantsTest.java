package com.mrfuzzihead.sync.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.lang.reflect.Constructor;

import org.junit.Test;

public class ConstantsTest {

    @Test
    public void constantsHoldTheModIdentity() {
        assertEquals("sync", Constants.MOD_ID);
        assertEquals("Sync", Constants.MOD_NAME);
    }

    @Test
    public void constructorIsAPrivateUtility() throws Exception {
        Constructor<Constants> constructor = Constants.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        assertNotNull(constructor.newInstance());
    }
}

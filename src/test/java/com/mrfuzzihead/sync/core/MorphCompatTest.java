package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.common.core.MorphCompat;

/**
 * Verifies that the Morph compatibility wrappers delegate to the Morph API with the exact expected arguments.
 */
public class MorphCompatTest {

    @Test
    public void hasMorphDelegatesAndReturnsTrueWhenMorphed() {
        try (MockedStatic<morph.api.Api> api = Mockito.mockStatic(morph.api.Api.class)) {
            api.when(() -> morph.api.Api.hasMorph("Alice", false))
                .thenReturn(true);

            assertTrue(MorphCompat.hasMorph("Alice"));
            api.verify(() -> morph.api.Api.hasMorph("Alice", false));
        }
    }

    @Test
    public void hasMorphDelegatesAndReturnsFalseWhenNotMorphed() {
        try (MockedStatic<morph.api.Api> api = Mockito.mockStatic(morph.api.Api.class)) {
            api.when(() -> morph.api.Api.hasMorph("Bob", false))
                .thenReturn(false);

            assertFalse(MorphCompat.hasMorph("Bob"));
            api.verify(() -> morph.api.Api.hasMorph("Bob", false));
        }
    }

    @Test
    public void morphApiExposesTheWrappedMethods() throws Exception {
        Method hasMorph = morph.api.Api.class.getMethod("hasMorph", String.class, boolean.class);
        assertTrue("hasMorph must be static", Modifier.isStatic(hasMorph.getModifiers()));
        assertEquals(boolean.class, hasMorph.getReturnType());

        Method allowNextPlayerRender = morph.api.Api.class.getMethod("allowNextPlayerRender");
        assertTrue("allowNextPlayerRender must be static", Modifier.isStatic(allowNextPlayerRender.getModifiers()));
        assertEquals(void.class, allowNextPlayerRender.getReturnType());
    }

    @Test
    public void allowNextPlayerRenderDelegatesToMorphApi() {
        try (MockedStatic<morph.api.Api> api = Mockito.mockStatic(morph.api.Api.class)) {
            MorphCompat.allowNextPlayerRender();

            api.verify(() -> morph.api.Api.allowNextPlayerRender());
        }
    }
}

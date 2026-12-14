package com.mrfuzzihead.sync.common.core;

import cpw.mods.fml.common.Optional;

/**
 * The only place that calls into Morph's API.
 * <p>
 * Morph is a {@code compileOnly} dependency, so {@code morph.api.Api} does not exist at runtime when Morph is not
 * installed. FML leaves a plain call site alone: it defers resolution to first execution, which happens to work while
 * the called signatures stay primitive. A future Morph release returning or accepting a Morph type would turn the call
 * into a class-load failure (and, for a return type, resolve during verification). {@link Optional.Method} is FML's
 * supported guard: for a missing modid it strips the annotated method from the runtime class definition, so the class
 * itself still loads and the method simply cannot be called.
 * <p>
 * Callers must therefore keep their {@code Sync.hasMorphMod} guard before calling these methods. With Morph absent the
 * annotated methods are stripped, so calling one would throw {@link NoSuchMethodError}; the boolean is what keeps the
 * call from happening at all.
 * <p>
 * No class-level {@code morph.api.Api} import is used on purpose: the JVM resolves the constant pool entry lazily, at
 * first execution of the method body, exactly as FML's stripping assumes.
 */
public final class MorphCompat {

    private MorphCompat() {}

    /**
     * @return true if the named player is currently morphed
     */
    @Optional.Method(modid = "Morph")
    public static boolean hasMorph(String playerName) {
        return morph.api.Api.hasMorph(playerName, false);
    }

    /**
     * Tells Morph to let the next player render through, so a stored shell renders its occupant.
     */
    @Optional.Method(modid = "Morph")
    public static void allowNextPlayerRender() {
        morph.api.Api.allowNextPlayerRender();
    }
}

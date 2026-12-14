package com.mrfuzzihead.sync.common;

/**
 * Mod identity constants. Kept separate from {@link com.mrfuzzihead.sync.Sync} so the {@code @Mod} annotation, the
 * instance annotation, the config handler and the logger all read the same values without repeating string literals.
 */
public final class Constants {

    /**
     * Mod id as declared in {@code @Mod}, {@code mcmod.info} and the Forge/FML registries. Do not change without a
     * migration plan.
     */
    public static final String MOD_ID = "sync";

    /** Human-readable mod name used by the config GUI, log prefix and update checker. */
    public static final String MOD_NAME = "Sync";

    private Constants() {}
}

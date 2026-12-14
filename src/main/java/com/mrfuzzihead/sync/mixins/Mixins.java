package com.mrfuzzihead.sync.mixins;

import javax.annotation.Nonnull;

import com.gtnewhorizon.gtnhmixins.builders.IMixins;
import com.gtnewhorizon.gtnhmixins.builders.MixinBuilder;

/**
 * GTNHMixins registration list. Each constant names the phase and side of a group of mixins; {@link
 * EarlyMixinsLoader} passes the early phase's list to GTNHMixins, which drops side-inapplicable entries (the client
 * accessor is skipped on a dedicated server) before the config is loaded.
 */
public enum Mixins implements IMixins {

    MINECRAFT(new MixinBuilder().setPhase(Phase.EARLY)
        .addClientMixins("ThreadDownloadImageDataAccessor"));

    private final MixinBuilder builder;

    Mixins(MixinBuilder builder) {
        this.builder = builder;
    }

    @Nonnull
    @Override
    public MixinBuilder getBuilder() {
        return builder;
    }
}

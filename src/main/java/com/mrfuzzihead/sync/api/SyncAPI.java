package com.mrfuzzihead.sync.api;

import java.util.Collections;
import java.util.Map;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;

import com.mrfuzzihead.sync.Sync;

/**
 * Programmatic extension point for Sync.
 * <p>
 * The string IMC message {@code "treadmill"} documented in the README is a thin adapter over
 * {@link #registerTreadmillEntity(Class, int)}; third-party mods should call this class directly so the registration
 * is checked by the compiler instead of by a name lookup at load time.
 * <p>
 * The API holds no state of its own: the registration table lives on {@link Sync}, so a mod can register during
 * pre-initialization, initialization or IMC processing and see the same table either way.
 */
public final class SyncAPI {

    private SyncAPI() {}

    /**
     * Registers an entity class as treadmill-compatible with the given power output.
     * <p>
     * Registering a base class is the supported way to accept subclasses: registering {@code EntityTameable}
     * accepts wolves and ocelots, and registering {@code EntityAnimal} accepts every vanilla and modded animal.
     *
     * @param entityClass the entity class to register; must not be {@code null}, a player class, or anything else
     *                    that is not an {@link EntityLiving}
     * @param power       the power output for a latched adult of this class; must not be negative
     * @return {@code true} when the class was registered, {@code false} when the arguments were rejected
     */
    public static boolean registerTreadmillEntity(Class<? extends EntityLiving> entityClass, int power) {
        if (entityClass == null || power < 0 || EntityPlayer.class.isAssignableFrom(entityClass)) {
            return false;
        }

        Sync.treadmillEntityHashMap.put(entityClass, Integer.valueOf(power));
        return true;
    }

    /**
     * Resolves the registered power for a class, walking the superclass chain so a registration on a base class covers
     * its subclasses.
     * <p>
     * The walk stops before {@link Object}; if the class itself and every superclass are unregistered the result is
     * {@code null}. Interfaces are <em>not</em> walked: a registration on an interface is never consulted, so
     * registering an interface would silently do nothing.
     *
     * @param entityClass the class to resolve; {@code null} yields {@code null}
     * @return the registered power, or {@code null} when no class in the chain is registered
     */
    public static Integer powerFor(Class<?> entityClass) {
        Class<?> current = entityClass;
        while (current != null && current != Object.class) {
            if (Sync.isTreadmillEntityBlacklisted(current.getName())) {
                return null;
            }

            Integer power = Sync.treadmillEntityHashMap.get(current);
            if (power != null) {
                return power;
            }

            current = current.getSuperclass();
        }

        return null;
    }

    /** Returns whether {@link #powerFor(Class)} resolves a power for this class. */
    public static boolean isRegistered(Class<?> entityClass) {
        return powerFor(entityClass) != null;
    }

    /**
     * Returns a read-only view of the registration table. The view is live: later registrations are visible through
     * it, and any attempt to modify it throws {@link UnsupportedOperationException}.
     */
    public static Map<Class<? extends EntityLiving>, Integer> registry() {
        return Collections.unmodifiableMap(Sync.treadmillEntityHashMap);
    }
}

/**
 * Public extension points for Sync.
 * <p>
 * {@link com.mrfuzzihead.sync.api.SyncStartEvent} is a cancelable event fired on the server thread before a transfer
 * mutates any state. Canceling it aborts the sync before the origin shell is occupied and before any packet is sent.
 * Its player tags are defensive copies, so mutating them does not affect stored inventories; use
 * {@link com.mrfuzzihead.sync.api.SyncStartEvent#getShell()} and
 * {@link com.mrfuzzihead.sync.api.SyncStartEvent#getTargetDimension()} to inspect the destination.
 * <p>
 * {@link com.mrfuzzihead.sync.api.SyncAPI} is the typed treadmill registration entry point.
 * {@link com.mrfuzzihead.sync.api.SyncAPI#registerTreadmillEntity(Class, int)} registers an entity class,
 * {@link com.mrfuzzihead.sync.api.SyncAPI#powerFor(Class)} resolves power by walking the superclass chain, and
 * {@link com.mrfuzzihead.sync.api.SyncAPI#isRegistered(Class)} checks the chain; {@code registry} exposes a read-only
 * view. The {@code "treadmill"} IMC message is a thin adapter over this API.
 * <p>
 * The API is stable within a major version: changes are additive only, and existing method signatures and event
 * fields will not be removed or altered incompatibly until the next major release.
 */
package com.mrfuzzihead.sync.api;

package it.hurts.sskirillss.yagm.fabric.compat;

import it.hurts.sskirillss.yagm.event.death.tracker.GraveDeathTracker;

/**
 * Registers the platform specific compatibility handlers.
 *
 * <p>The optional integrations (Accessories, Trinkets, Backpacks, Sable) are not available for
 * Minecraft 26.3 yet, so only the platform independent parts are wired up here. The generic
 * compat API ({@code api.compat}) is still in place and can be hooked up again as soon as the
 * corresponding mods are released for 26.3.</p>
 */
public class FabricCompatImpl {

    public static void registerPlatformHandlers() {
        GraveDeathTracker.getdeathhandler();
    }
}

package it.hurts.sskirillss.yagm;

import it.hurts.sskirillss.yagm.api.compat.YAGMCompat;
import it.hurts.sskirillss.yagm.init.*;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class YAGMCommon {
    public static final String MODID = "yagm";
    public static Logger LOGGER = LoggerFactory.getLogger(MODID);

    public static void init(){
        ConfigRegistry.init();
        BlockRegistry.init();
        BlockEntityRegistry.init();
        EntityRegistry.init();
        ItemsRegistry.init();
        EventRegistry.init();
        CommandRegistry.init();
        SoundRegistry.init();
        ParticleRegistry.init();
        CreativeTabsRegistry.init();
        DefaultVariantsRegistry.registerAll();
        YAGMCompat.init();

    }

    public static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(YAGMCommon.MODID, name);
    }
}

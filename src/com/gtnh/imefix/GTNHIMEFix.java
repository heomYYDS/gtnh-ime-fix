package com.gtnh.imefix;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;

/**
 * GTNH IME Fix - a small client-only 1.7.10 Forge mod that keeps the Windows IME
 * disabled while playing and only enables it while a text field really has focus.
 *
 * The mod deliberately uses no coremod, Mixin or ASM transformer.  It only listens
 * on the FML client tick bus and talks to imm32/user32 through JNA, so it cannot
 * break class transformation in large 1.7.10 packs such as GT New Horizons.
 */
@Mod(
    modid = GTNHIMEFix.MODID,
    name = GTNHIMEFix.NAME,
    version = GTNHIMEFix.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    acceptableRemoteVersions = "*")
public class GTNHIMEFix {

    public static final String MODID = "gtnhimefix";
    public static final String NAME = "GTNH IME Fix";
    public static final String VERSION = "1.1.0";

    public static final Logger LOG = LogManager.getLogger(MODID);

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (System.getProperty("gtnhimefix.disable") != null) {
            LOG.info("GTNH IME Fix disabled by -Dgtnhimefix.disable");
            return;
        }
        if (!FMLCommonHandler.instance().getSide().isClient()) {
            LOG.info("GTNH IME Fix is client-only; doing nothing on the dedicated server");
            return;
        }
        boolean borderless = Lwjgl3ifyCompat.enableBorderlessFullscreen();
        ClientTickHandler handler = new ClientTickHandler();
        FMLCommonHandler.instance().bus().register(handler);
        LOG.info(
            "GTNH IME Fix {} initialized (client-side, no Mixin/ASM); borderlessFullscreen={}",
            VERSION,
            borderless);
    }
}

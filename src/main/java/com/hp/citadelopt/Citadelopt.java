package com.hp.citadelopt;

import com.hp.citadelopt.biome.SpawnBiomeOpt;
import com.hp.citadelopt.pathfinding.PathfindingOpt;
import com.hp.citadelopt.web.PatreonAsync;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Citadel Optimization 模组主入口。
 */
@Mod(Citadelopt.MOD_ID)
public final class Citadelopt {
    public static final String MOD_ID = "citadelopt";

    public Citadelopt(FMLJavaModLoadingContext context) {
        context.registerConfig(ModConfig.Type.COMMON, OptConfig.SPEC);
        IEventBus modBus = context.getModEventBus();
        modBus.addListener((ModConfigEvent.Loading e) -> OptConfig.onLoad(e));
        modBus.addListener((ModConfigEvent.Reloading e) -> OptConfig.onLoad(e));

        modBus.addListener((FMLLoadCompleteEvent event) -> {
            if (!OptConfig.localPatronListOnly && !OptConfig.asyncPatreonFetch && OptConfig.fixClientLeaksAndCache) {
                event.enqueueWork(PatreonAsync::indexSynchronousList);
            }
        });

        // 标签重载时递增版本号，使 SpawnBiomeData 群系缓存自动失效
        MinecraftForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> SpawnBiomeOpt.onTagsUpdated());

        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                PathfindingOpt.expireCooldowns();
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> PathfindingOpt.stopServer());

        // 开发测试诊断命令，正式 jar 不含 diag 包，用反射避免类链接
        if (Boolean.getBoolean("citadelopt.diag")) {
            try {
                Class.forName("com.hp.citadelopt.diag.DiagCommands").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        if (Boolean.getBoolean("citadelopt.clientdiag")) {
            try {
                Class.forName("com.hp.citadelopt.diag.ClientDiagTest").getMethod("init", IEventBus.class).invoke(null, modBus);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}

package com.hp.citadelopt.client;

import com.github.alexthe666.citadel.client.event.EventLivingRenderer;
import com.hp.citadelopt.event.EventListenerCache;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.eventbus.ListenerList;

/**
 * 客户端 Citadel 高频渲染事件的监听器存在性守卫。
 * 仅在客户端加载，避免专用服务端引用客户端事件类。
 */
@OnlyIn(Dist.CLIENT)
public final class ClientEventGuards {
    private static final ListenerList PRE_SETUP = EventListenerCache.resolveListenerList(EventLivingRenderer.PreSetupAnimations.class);
    private static final ListenerList POST_SETUP = EventListenerCache.resolveListenerList(EventLivingRenderer.PostSetupAnimations.class);
    private static final ListenerList POST_RENDER = EventListenerCache.resolveListenerList(EventLivingRenderer.PostRenderModel.class);
    private static final ListenerList SETUP_ROTATIONS = EventListenerCache.resolveListenerList(EventLivingRenderer.SetupRotations.class);

    private ClientEventGuards() {
    }

    public static boolean hasPreSetupAnimationsListeners() {
        return EventListenerCache.hasListeners(PRE_SETUP);
    }

    public static boolean hasPostSetupAnimationsListeners() {
        return EventListenerCache.hasListeners(POST_SETUP);
    }

    public static boolean hasPostRenderModelListeners() {
        return EventListenerCache.hasListeners(POST_RENDER);
    }

    public static boolean hasSetupRotationsListeners() {
        return EventListenerCache.hasListeners(SETUP_ROTATIONS);
    }
}

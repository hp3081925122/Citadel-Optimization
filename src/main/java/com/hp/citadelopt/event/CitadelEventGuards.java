package com.hp.citadelopt.event;

import com.github.alexthe666.citadel.animation.AnimationEvent;
import com.github.alexthe666.citadel.server.event.EventChangeEntityTickRate;
import com.github.alexthe666.citadel.server.event.EventMergeStructureSpawns;
import net.minecraftforge.eventbus.ListenerList;

/**
 * 服务端/双端 Citadel 高频 Forge 事件的监听器存在性守卫。
 * 底层动态读取 Forge ListenerList，运行时注册的任何监听器都会立即生效。
 */
public final class CitadelEventGuards {
    private static final ListenerList ANIMATION_START = EventListenerCache.resolveListenerList(AnimationEvent.Start.class);
    private static final ListenerList ANIMATION_TICK = EventListenerCache.resolveListenerList(AnimationEvent.Tick.class);
    private static final ListenerList CHANGE_ENTITY_TICK_RATE = EventListenerCache.resolveListenerList(EventChangeEntityTickRate.class);
    private static final ListenerList MERGE_STRUCTURE_SPAWNS = EventListenerCache.resolveListenerList(EventMergeStructureSpawns.class);

    private CitadelEventGuards() {
    }

    public static boolean hasAnimationStartListeners() {
        return EventListenerCache.hasListeners(ANIMATION_START);
    }

    public static boolean hasAnimationTickListeners() {
        return EventListenerCache.hasListeners(ANIMATION_TICK);
    }

    public static boolean hasChangeEntityTickRateListeners() {
        return EventListenerCache.hasListeners(CHANGE_ENTITY_TICK_RATE);
    }

    public static boolean hasMergeStructureSpawnsListeners() {
        return EventListenerCache.hasListeners(MERGE_STRUCTURE_SPAWNS);
    }
}

package com.hp.citadelopt.event;

import com.hp.citadelopt.OptConfig;
import java.lang.reflect.Field;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.ListenerList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 实时检查指定 Forge 事件在 MinecraftForge.EVENT_BUS 上是否存在监听器。
 * 稳态仅做一次 ListenerList 内部缓存数组长度判断，零分配、线程安全，且动态感知运行时增删监听器。
 */
public final class EventListenerCache {
    private static final Logger LOGGER = LoggerFactory.getLogger("citadelopt");
    private static final int FORGE_BUS_ID = resolveForgeBusId();

    private EventListenerCache() {
    }

    private static int resolveForgeBusId() {
        try {
            if (MinecraftForge.EVENT_BUS instanceof EventBus) {
                Field f = EventBus.class.getDeclaredField("busID");
                f.setAccessible(true);
                return f.getInt(MinecraftForge.EVENT_BUS);
            }
        } catch (Throwable t) {
            LOGGER.warn("Failed to resolve Forge EventBus busID, falling back to always-post", t);
        }
        return -1;
    }

    /** 解析事件子类由 Forge EventSubclassTransformer 生成的静态 LISTENER_LIST 字段。 */
    public static ListenerList resolveListenerList(Class<?> eventClass) {
        try {
            Field f = eventClass.getDeclaredField("LISTENER_LIST");
            f.setAccessible(true);
            Object val = f.get(null);
            if (val instanceof ListenerList list) {
                return list;
            }
        } catch (Throwable t) {
            LOGGER.debug("Cannot resolve LISTENER_LIST for {}, falling back to always-post", eventClass.getName());
        }
        return null;
    }

    /** 返回 true 表示必须照常派发事件；返回 false 表示当前事件总线上确认无任何监听器，可安全跳过。 */
    public static boolean hasListeners(ListenerList list) {
        if (!OptConfig.skipUnusedForgeEvents || FORGE_BUS_ID < 0 || list == null) {
            return true;
        }
        return list.getListeners(FORGE_BUS_ID).length > 0;
    }
}

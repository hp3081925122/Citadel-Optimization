package com.hp.citadelopt.mixin.client;

import com.github.alexthe666.citadel.ClientProxy;
import com.github.alexthe666.citadel.client.tick.ClientTickRateTracker;
import com.github.alexthe666.citadel.item.ItemWithHoverAnimation;
import com.github.alexthe666.citadel.server.event.EventChangeEntityTickRate;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.client.PatreonCache;
import com.hp.citadelopt.event.CitadelEventGuards;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 优化 ClientProxy：
 * 1. canEntityTickClient 走 O(1) 无修改器快路径并守卫 EventChangeEntityTickRate；
 * 2. 修复 prevMouseOverProgresses 只增不删导致的 ItemStack 内存泄漏，并在空闲时跳过 Map 操作；
 * 3. playerRender 用 O(1) PatreonCache 取代 Citadel.PATREONS.contains 线性扫描；
 * 4. 配合 CitadelOptMixinPlugin 移除空体 postRenderStage 的 @SubscribeEvent。
 */
@Mixin(value = ClientProxy.class, remap = false)
public abstract class ClientProxyMixin {
    @Shadow
    @Final
    private Map<ItemStack, Float> prevMouseOverProgresses;

    @Shadow
    @Final
    private Map<ItemStack, Float> mouseOverProgresses;

    @Shadow
    private ItemStack lastHoveredItem;

    @Inject(method = "canEntityTickClient", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fastCanEntityTickClient(Level level, Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!OptConfig.fastTickRateGuard) {
            return;
        }
        ClientTickRateTracker tracker = ClientTickRateTracker.getForClient(Minecraft.getInstance());
        if (tracker.specialTickRateEntities.isEmpty() && tracker.tickRateModifierList.isEmpty()) {
            cir.setReturnValue(true);
            return;
        }
        if (tracker.isTickingHandled(entity)) {
            cir.setReturnValue(false);
            return;
        }
        float mod = tracker.getEntityTickLengthModifier(entity);
        if (mod != 1.0f) {
            if (CitadelEventGuards.hasChangeEntityTickRateListeners()) {
                EventChangeEntityTickRate event = new EventChangeEntityTickRate(entity, mod);
                MinecraftForge.EVENT_BUS.post(event);
                if (event.isCanceled()) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            tracker.addTickBlockedEntity(entity);
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "tickMouseOverAnimations", at = @At("HEAD"), cancellable = true)
    private void citadelopt$fixMouseOverLeak(CallbackInfo ci) {
        if (!OptConfig.fixClientLeaksAndCache) {
            return;
        }
        if (this.lastHoveredItem == null && this.mouseOverProgresses.isEmpty()) {
            if (!this.prevMouseOverProgresses.isEmpty()) {
                this.prevMouseOverProgresses.clear();
            }
            ci.cancel();
            return;
        }
        this.prevMouseOverProgresses.clear();
        this.prevMouseOverProgresses.putAll(this.mouseOverProgresses);
        if (this.lastHoveredItem != null) {
            float prev = this.mouseOverProgresses.getOrDefault(this.lastHoveredItem, 0.0f);
            float maxTime = 5.0f;
            Item item = this.lastHoveredItem.getItem();
            if (item instanceof ItemWithHoverAnimation hoverOver) {
                maxTime = hoverOver.getMaxHoverOverTime(this.lastHoveredItem);
            }
            if (prev < maxTime) {
                this.mouseOverProgresses.put(this.lastHoveredItem, prev + 1.0f);
            }
        }
        if (!this.mouseOverProgresses.isEmpty()) {
            Iterator<Map.Entry<ItemStack, Float>> it = this.mouseOverProgresses.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<ItemStack, Float> next = it.next();
                if (this.lastHoveredItem != null && next.getKey() == this.lastHoveredItem) {
                    continue;
                }
                float progress = next.getValue();
                if (progress <= 0.0f) {
                    it.remove();
                } else {
                    next.setValue(progress - 1.0f);
                }
            }
        }
        this.lastHoveredItem = null;
        ci.cancel();
    }

    @Redirect(
            method = "playerRender",
            at = @At(value = "INVOKE", target = "Ljava/util/List;contains(Ljava/lang/Object;)Z")
    )
    private boolean citadelopt$fastPatreonLookup(List<String> list, Object username) {
        if (OptConfig.fixClientLeaksAndCache && username instanceof String name) {
            return PatreonCache.isPatreon(name);
        }
        return list.contains(username);
    }
}

package com.hp.citadelopt.mixin;

import com.github.alexthe666.citadel.web.WebHelper;
import com.hp.citadelopt.OptConfig;
import com.hp.citadelopt.web.PatreonAsync;
import java.io.BufferedReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 拦截 Citadel 启动阶段对 patreon.txt 的同步 HTTP 拉取，改为守护线程异步加载，
 * 避免无外网或 GitHub 慢时启动卡死数秒，并修复 Citadel 兜底加载类加载器 NPE。
 */
@Mixin(value = WebHelper.class, remap = false)
public abstract class WebHelperMixin {
    @Inject(method = "getURLContents", at = @At("HEAD"), cancellable = true)
    private static void citadelopt$asyncPatreon(String urlString, String backupFileLoc,
                                                CallbackInfoReturnable<BufferedReader> cir) {
        if (!OptConfig.localPatronListOnly && !OptConfig.asyncPatreonFetch) {
            return;
        }
        if (PatreonAsync.isCitadelList(urlString, backupFileLoc)) {
            cir.setReturnValue(PatreonAsync.startAsyncPatreonFetch(urlString, backupFileLoc));
        }
    }
}

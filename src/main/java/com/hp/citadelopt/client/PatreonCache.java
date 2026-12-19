package com.hp.citadelopt.client;

import com.github.alexthe666.citadel.Citadel;
import com.hp.citadelopt.web.PatreonNames;
import java.util.List;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class PatreonCache {
    private PatreonCache() {
    }

    public static boolean isPatreon(String username) {
        List<String> list = Citadel.PATREONS;
        // 第三方替换成普通列表时无法观察同长度的写入，直接查询该列表。
        return list instanceof PatreonNames names ? names.containsName(username)
                : list != null && list.contains(username);
    }
}

package com.hp.citadelopt.web;

import com.github.alexthe666.citadel.Citadel;
import com.github.alexthe666.citadel.web.WebHelper;
import com.hp.citadelopt.OptConfig;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 由同一个入口发布本地初值和远端更新，防止原版的逐行追加覆盖新名单。 */
public final class PatreonAsync {
    private static final Logger LOGGER = LoggerFactory.getLogger("citadelopt");
    private static final AtomicBoolean FETCH_STARTED = new AtomicBoolean(false);
    private static final String BACKUP = "assets/citadel/patreon.txt";
    private static final String URL_TEXT = "https://raw.githubusercontent.com/Alex-the-666/Citadel/master/src/main/resources/" + BACKUP;

    private PatreonAsync() {
    }

    public static boolean isCitadelList(String url, String backup) {
        return URL_TEXT.equals(url) && BACKUP.equals(backup);
    }

    public static void indexSynchronousList() {
        List<String> original = Citadel.PATREONS;
        if (original != null && original.getClass() == ArrayList.class) {
            Citadel.PATREONS = new PatreonNames(original);
        }
    }

    /** 用正确的类加载器读取内置资源，避免 Citadel 原版 WebHelper.class.getClass().getClassLoader() 返回 null 导致 NPE。 */
    public static BufferedReader openLocalBackup(String backupFileLoc) {
        if (backupFileLoc == null || backupFileLoc.isEmpty()) {
            return null;
        }
        ClassLoader cl = WebHelper.class.getClassLoader();
        if (cl == null) {
            cl = Thread.currentThread().getContextClassLoader();
        }
        if (cl == null) {
            return null;
        }
        InputStream stream = cl.getResourceAsStream(backupFileLoc);
        if (stream == null && !backupFileLoc.startsWith("/")) {
            stream = WebHelper.class.getResourceAsStream("/" + backupFileLoc);
        }
        if (stream == null) {
            return null;
        }
        return new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
    }

    public static BufferedReader startAsyncPatreonFetch(String urlString, String backupFileLoc) {
        if (FETCH_STARTED.compareAndSet(false, true)) {
            List<String> initial = new ArrayList<>(Citadel.PATREONS);
            try (BufferedReader backup = openLocalBackup(backupFileLoc)) {
                if (backup != null) {
                    String line;
                    while ((line = backup.readLine()) != null) {
                        initial.add(line);
                    }
                }
            } catch (IOException ex) {
                LOGGER.debug("Cannot read the bundled patron list", ex);
            }
            PatreonNames names = new PatreonNames(initial);
            Citadel.PATREONS = names;
            if (!OptConfig.localPatronListOnly) {
                Object initialVersion = names.version();
                Thread worker = new Thread(() -> fetchRemotePatreons(urlString, names, initialVersion), "CitadelOpt-Patreon-Fetch");
                worker.setDaemon(true);
                worker.start();
            } else {
                LOGGER.debug("Using bundled Citadel patron list with {} entries", names.size());
            }
        }
        // 原版会将读取结果逐行加入共享列表，初值已发布，此处让它直接读到结尾。
        return new BufferedReader(new StringReader(""));
    }

    private static void fetchRemotePatreons(String urlString, PatreonNames names, Object initialVersion) {
        try {
            URLConnection conn = new URL(urlString).openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            List<String> fetched = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isEmpty()) {
                        fetched.add(line);
                    }
                }
            }
            if (!fetched.isEmpty() && Citadel.PATREONS == names && names.replaceIfCurrent(initialVersion, fetched)) {
                LOGGER.debug("Updated Citadel patron index with {} entries", fetched.size());
            }
        } catch (IOException | RuntimeException ex) {
            LOGGER.debug("Async patron list fetch failed: {}", ex.toString());
        }
    }
}

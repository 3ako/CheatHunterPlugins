package ch.zako.cheathunter.paper.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.backend.Transport;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

class SiteConnectionTest {
    @Test
    void withoutAProxyTheChannelIsNotOpened() {
        List<String> used = new ArrayList<>();
        Plugin plugin = (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(), new Class<?>[] {Plugin.class}, (proxy, method, arguments) -> {
                    used.add(method.getName());
                    return NOPLogger.NOP_LOGGER;
                });
        Transport transport = new SiteConnection(plugin, null).throughProxy(null, null, null, false);
        assertTrue(transport.call(null, Action.GET_CHECK, "{}").isCompletedExceptionally());
        assertEquals(List.of("getSLF4JLogger"), used);
    }
}

package ch.zako.cheathunter.core.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import org.junit.jupiter.api.Test;

class IpHashTest {
    @Test
    void hashesAsTheBackendDoes() {
        assertEquals("4:a786f7991a327f240033f457d7aac96ea87cefcc1ca5f4d12b92e3fbab26717a", hash("203.0.113.7"));
        assertEquals(
                "6:d4db55715ac7fe56a632390f7a0dedfc50672c8a1185ece1c17860ea31fde403", hash("2001:db8:1:2:aaaa::1"));
        assertTrue(hash("127.0.0.1").startsWith("4-local:"));
        assertTrue(hash("100.64.0.1").startsWith("4-local:"));
        assertTrue(hash("100.128.0.1").startsWith("4:"));
        assertTrue(hash("fd12::1").startsWith("6-local:"));
        assertNull(IpHash.of("salt", null));
        assertNull(IpHash.of("salt", InetSocketAddress.createUnresolved("player.invalid", 1)));
    }

    private static String hash(String ip) {
        return IpHash.of("salt", new InetSocketAddress(ip, 1));
    }
}

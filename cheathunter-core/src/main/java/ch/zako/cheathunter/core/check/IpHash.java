package ch.zako.cheathunter.core.check;

import jakarta.annotation.Nullable;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;

@UtilityClass
public class IpHash {
    private static final HexFormat HEX = HexFormat.of();

    @Nullable @SneakyThrows
    public String of(String salt, @Nullable InetSocketAddress address) {
        InetAddress ip = address == null ? null : address.getAddress();
        if (ip == null) {
            return null;
        }
        byte[] bytes = ip.getAddress();
        boolean v4 = bytes.length == 4;
        boolean local = ip.isLoopbackAddress() || ip.isSiteLocalAddress() || ip.isLinkLocalAddress() || shared(bytes);
        // only the first 8 bytes of an IPv6 address are used, see docs/data.md
        String network = HEX.formatHex(bytes, 0, v4 ? 4 : 8);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(salt.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String hash = HEX.formatHex(mac.doFinal(network.getBytes(StandardCharsets.UTF_8)));
        return (v4 ? "4" : "6") + (local ? "-local:" : ":") + hash;
    }

    // carrier NAT 100.64.0.0/10 and private IPv6 fc00::/7
    private static boolean shared(byte[] ip) {
        return ip.length == 4 ? ip[0] == 100 && (ip[1] & 0xC0) == 64 : (ip[0] & 0xFE) == 0xFC;
    }
}

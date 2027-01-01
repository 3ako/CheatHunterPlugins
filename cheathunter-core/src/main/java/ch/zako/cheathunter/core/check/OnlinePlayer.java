package ch.zako.cheathunter.core.check;

import ch.zako.cheathunter.api.PlatformPlayer;
import jakarta.annotation.Nullable;
import java.net.InetSocketAddress;

public interface OnlinePlayer extends PlatformPlayer {
    String CHANNEL = "cheathunter:bind";

    @Nullable String server();

    @Nullable InetSocketAddress address();

    void sendJunk(byte[] junk);
}

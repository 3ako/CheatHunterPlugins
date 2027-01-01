package io.papermc.paper.network;

import net.kyori.adventure.key.Key;

public final class ChannelInitializeListenerHolder {
    public static native void addListener(Key key, ChannelInitializeListener listener);

    public static native ChannelInitializeListener removeListener(Key key);
}

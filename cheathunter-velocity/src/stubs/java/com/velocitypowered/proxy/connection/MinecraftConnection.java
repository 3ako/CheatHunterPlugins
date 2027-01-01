package com.velocitypowered.proxy.connection;

import io.netty.channel.Channel;

public abstract class MinecraftConnection {
    public abstract Channel getChannel();
}

package ch.zako.cheathunter.paper.network;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.handler.codec.DecoderException;
import jakarta.annotation.Nullable;
import java.io.IOException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class BreakDetector extends ChannelDuplexHandler {
    Channel channel;

    // only the first event counts: a close by the server is followed by errors of the network
    @NonFinal
    @Nullable volatile Boolean byClient;

    @NonFinal
    volatile boolean badPacket;

    // behind a proxy a lost connection says nothing about the client
    boolean brokenByClient(boolean behindProxy) {
        return Boolean.TRUE.equals(byClient) && (badPacket || !behindProxy);
    }

    private void ended(boolean client) {
        if (byClient == null) {
            byClient = client;
        }
    }

    // a handler of an unloaded plugin would break the connection
    void remove() {
        channel.eventLoop().execute(() -> {
            if (channel.pipeline().context(this) != null) {
                channel.pipeline().remove(this);
            }
        });
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        // a bad packet is made by the client, any other error by a handler here
        if (byClient == null) {
            badPacket = cause instanceof DecoderException;
        }
        ended(cause instanceof IOException || cause instanceof DecoderException);
        context.fireExceptionCaught(cause);
    }

    @Override
    public void close(ChannelHandlerContext context, ChannelPromise promise) {
        ended(false);
        context.close(promise);
    }
}

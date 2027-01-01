package ch.zako.cheathunter.paper.network;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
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
    @Nullable volatile Boolean lost;

    boolean lost() {
        return Boolean.TRUE.equals(lost);
    }

    private void ended(boolean network) {
        if (lost == null) {
            lost = network;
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
        // any other error is of a bad packet or of a handler here
        ended(cause instanceof IOException);
        context.fireExceptionCaught(cause);
    }

    @Override
    public void close(ChannelHandlerContext context, ChannelPromise promise) {
        ended(false);
        context.close(promise);
    }
}

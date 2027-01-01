package ch.zako.cheathunter.velocity;

import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.proxy.connection.client.ConnectedPlayer;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelException;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.handler.codec.DecoderException;
import jakarta.annotation.Nullable;
import java.io.IOException;
import java.util.NoSuchElementException;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

// Velocity does not say who ended the connection. Only watches
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class QuitDetector extends ChannelDuplexHandler {
    // null: still connected
    @NonFinal
    @Nullable volatile Boolean quit;

    // null: the client was gone before the end of the login
    @Nullable static QuitDetector install(Player player) {
        return install(((ConnectedPlayer) player).getConnection().getChannel());
    }

    @Nullable static QuitDetector install(Channel channel) {
        QuitDetector detector = new QuitDetector();
        try {
            // the last one before Velocity: sees a close by Velocity and an error of the network before it does
            channel.pipeline().addBefore("handler", "cheathunter-quit", detector);
        } catch (NoSuchElementException e) {
            // a closed channel has lost its handlers, an open one never had this name
            if (channel.isActive()) {
                throw e;
            }
            return null;
        }
        return detector;
    }

    // the server of the player has kicked them, stopped or crashed: it knows itself what to do
    void closedByServer() {
        ended(false);
    }

    boolean quit() {
        return Boolean.TRUE.equals(quit);
    }

    // only the first counts
    private void ended(boolean quits) {
        if (quit == null) {
            quit = quits;
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) {
        ended(true);
        context.fireChannelInactive();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        // a bad packet is made by the client, a silent one times out, any other error is of a handler here
        ended(cause instanceof IOException || cause instanceof DecoderException || cause instanceof ChannelException);
        context.fireExceptionCaught(cause);
    }

    @Override
    public void close(ChannelHandlerContext context, ChannelPromise promise) {
        // a kick by the proxy
        ended(true);
        context.close(promise);
    }
}

package ch.zako.cheathunter.velocity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.channel.ChannelException;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;
import java.io.IOException;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

class QuitDetectorTest {
    private final QuitDetector detector = new QuitDetector();
    private final EmbeddedChannel channel = new EmbeddedChannel(detector);

    @Test
    void theClientClosesTheConnection() {
        assertFalse(detector.quit());
        channel.pipeline().fireChannelInactive();
        channel.close();
        assertTrue(detector.quit());
    }

    @Test
    void theNetworkBreaks() {
        channel.pipeline().fireExceptionCaught(new IOException("Connection reset"));
        channel.close();
        assertTrue(detector.quit());
        assertThrows(IOException.class, channel::checkException);
    }

    @Test
    void theProxyKicks() {
        channel.close();
        assertTrue(detector.quit());
    }

    @Test
    void aServerThatKicksOrCrashesDecidesItself() {
        detector.closedByServer();
        channel.close();
        assertFalse(detector.quit());
    }

    @Test
    void aBadPacketIsAQuit() {
        channel.pipeline().fireExceptionCaught(new DecoderException("bad packet"));
        channel.close();
        assertTrue(detector.quit());
        assertThrows(DecoderException.class, channel::checkException);
    }

    @Test
    void anErrorOfAHandlerIsNoQuit() {
        channel.pipeline().fireExceptionCaught(new IllegalStateException("handler"));
        channel.close();
        assertFalse(detector.quit());
    }

    @Test
    void theProxyGivesUpOnASilentClient() {
        channel.pipeline().fireExceptionCaught(new ChannelException("timed out"));
        channel.close();
        assertTrue(detector.quit());
        assertThrows(ChannelException.class, channel::checkException);
    }

    @Test
    void aClientGoneDuringTheLoginIsNotAnUnknownVersion() {
        EmbeddedChannel gone = new EmbeddedChannel();
        gone.close();
        assertNull(QuitDetector.install(gone));
        assertThrows(NoSuchElementException.class, () -> QuitDetector.install(new EmbeddedChannel()));
    }
}

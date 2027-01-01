package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import ch.zako.cheathunter.core.proxy.RequestRules;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.ServerConnection;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.slf4j.Logger;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaperRequests {
    private static final Reply TOO_MANY =
            new Reply(429, "{\"code\":\"too_many_requests\",\"message\":\"Too many requests from this server\"}");

    RequestHandler handler;
    Logger logger;
    RequestLimit limit = new RequestLimit();

    @Subscribe
    public void onMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(GameServers.CHANNEL)) {
            return;
        }
        // handled for any sender: a client must neither ask here nor reach a server through this channel
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (!(event.getSource() instanceof ServerConnection server)) {
            return;
        }
        try {
            handle(server, event.getData());
        } catch (RuntimeException e) {
            logger.warn("Bad request from {}: {}", server.getServerInfo().getName(), e.toString());
        }
    }

    private void handle(ServerConnection server, byte[] data) {
        ProxyChannel.Request received = ProxyChannel.decode(data, ProxyChannel.Request.class);
        ProxyChannel.Request request = RequestRules.check(
                received, server.getPlayer().getUniqueId(), server.getPlayer().getUsername());
        if (request == null) {
            logger.warn("Forbidden request from {}: {}", server.getServerInfo().getName(), received.action());
            return;
        }
        int count = limit.count(server.getServerInfo().getName(), request.action());
        if (count > RequestLimit.PER_MINUTE) {
            if (count == RequestLimit.PER_MINUTE + 1) {
                logger.warn("Too many requests from {}", server.getServerInfo().getName());
            }
            answer(server, request.id(), TOO_MANY);
            return;
        }
        handler.handle(server, request).whenComplete((reply, error) -> {
            if (error != null) {
                logger.warn("CheatHunter did not answer {}: {}", request.action(), error.toString());
            }
            answer(server, request.id(), error == null ? reply : Reply.UNAVAILABLE);
        });
    }

    private static void answer(ServerConnection server, UUID request, Reply reply) {
        server.sendPluginMessage(
                GameServers.CHANNEL,
                ProxyChannel.encode(new ProxyChannel.Answer(request, reply.status(), reply.body())));
    }
}

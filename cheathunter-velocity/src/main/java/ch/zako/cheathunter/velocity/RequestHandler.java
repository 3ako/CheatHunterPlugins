package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.CheatHunter;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.backend.message.ConnectPlayer;
import ch.zako.cheathunter.core.backend.message.CreatedCheck;
import ch.zako.cheathunter.core.backend.message.HeldElsewhere;
import ch.zako.cheathunter.core.backend.message.ReleaseCheck;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import com.velocitypowered.api.proxy.ServerConnection;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class RequestHandler {
    // null: no server key or a reload is on
    Supplier<CheatHunter> running;
    HoldRelay holds;
    GameServers servers;

    CompletableFuture<Reply> handle(ServerConnection server, ProxyChannel.Request request) {
        return switch (request.action()) {
            case HOLD_PLAYER -> holdPlayer(server);
            case CONNECT_PLAYER -> connectPlayer(server, request);
            case CREATE_CHECK -> createCheck(server, request);
            case RELEASE_CHECK -> releaseCheck(server, request);
            default -> forward(server, request);
        };
    }

    private CompletableFuture<Reply> holdPlayer(ServerConnection server) {
        HeldElsewhere elsewhere =
                holds.claim(server.getPlayer(), server.getServerInfo().getName());
        return CompletableFuture.completedFuture(Reply.of(elsewhere));
    }

    private CompletableFuture<Reply> connectPlayer(ServerConnection server, ProxyChannel.Request request) {
        String target = request.as(ConnectPlayer.class).server();
        boolean known = servers.connect(server.getPlayer(), target);
        return CompletableFuture.completedFuture(known ? new Reply(200, "{}") : Reply.UNAVAILABLE);
    }

    private CompletableFuture<Reply> createCheck(ServerConnection server, ProxyChannel.Request request) {
        // before the answer: the game server holds the player as soon as it has it
        return forward(server, request).thenApply(reply -> {
            if (reply.ok()) {
                holds.created(reply.as(CreatedCheck.class).id());
            }
            return reply;
        });
    }

    private CompletableFuture<Reply> releaseCheck(ServerConnection server, ProxyChannel.Request request) {
        UUID check = request.as(ReleaseCheck.class).checkId();
        String asker = server.getServerInfo().getName();
        // it has already let the player go and asks until the backend knows
        if (holds.holds(check, asker)) {
            holds.released(check, asker);
            return forward(server, request);
        }
        // from the queue: asked only once, so the player stays held if the backend is down
        return forward(server, request).thenApply(reply -> {
            if (reply.ok() || reply.status() == 404) {
                holds.released(check, asker);
            }
            return reply;
        });
    }

    private CompletableFuture<Reply> forward(ServerConnection server, ProxyChannel.Request request) {
        CheatHunter cheatHunter = running.get();
        if (cheatHunter == null) {
            return CompletableFuture.completedFuture(Reply.UNAVAILABLE);
        }
        return cheatHunter.call(
                new VelocityPlayer(server.getPlayer()), request.action(), request.language(), request.body());
    }
}

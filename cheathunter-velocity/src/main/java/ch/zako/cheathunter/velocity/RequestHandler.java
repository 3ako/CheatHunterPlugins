package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.CheatHunter;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.backend.message.AddedMember;
import ch.zako.cheathunter.core.backend.message.ApiError;
import ch.zako.cheathunter.core.backend.message.CheckRef;
import ch.zako.cheathunter.core.backend.message.ConnectPlayer;
import ch.zako.cheathunter.core.backend.message.CreateCheck;
import ch.zako.cheathunter.core.backend.message.CreatedCheck;
import ch.zako.cheathunter.core.backend.message.HeldElsewhere;
import ch.zako.cheathunter.core.backend.message.LoginCode;
import ch.zako.cheathunter.core.backend.message.ReleaseCheck;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import com.google.gson.Gson;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ServerConnection;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.slf4j.Logger;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class RequestHandler {
    private static final Gson GSON = new Gson();
    private static final Reply SHOWN = Reply.of(new AddedMember(null, true));
    private static final String FOREIGN = "Another server has this check";
    private static final Reply TOO_MANY =
            new Reply(429, "{\"code\":\"too_many_requests\",\"message\":\"Too many requests from this server\"}");

    // null: no server key or a reload is on
    Supplier<CheatHunter> running;
    HoldRelay holds;
    GameServers servers;
    ProxyTexts texts;
    Logger logger;
    RequestLimit limit = new RequestLimit();

    CompletableFuture<Reply> handle(ServerConnection server, ProxyChannel.Request request) {
        return switch (request.action()) {
            case HOLD_PLAYER -> holdPlayer(server, request);
            case CONNECT_PLAYER -> connectPlayer(server, request);
            case CREATE_CHECK -> createCheck(server, request);
            case RELEASE_CHECK -> releaseCheck(server, request);
            case CANCEL_CHECK, ASK_FOR_MODERATOR -> ownCheck(server, request);
            case ADD_MEMBER -> addMember(server, request);
            case LOGIN_MEMBER -> loginMember(server, request);
            default -> forward(server, request);
        };
    }

    private CompletableFuture<Reply> holdPlayer(ServerConnection server, ProxyChannel.Request request) {
        String asker = server.getServerInfo().getName();
        holds.claim(server.getPlayer(), asker);
        // null: asks only to hold the player
        UUID check = request.as(CheckRef.class).checkId();
        boolean elsewhere = check != null && holds.foreign(check, asker);
        return CompletableFuture.completedFuture(Reply.of(new HeldElsewhere(elsewhere ? Set.of(check) : Set.of())));
    }

    private CompletableFuture<Reply> connectPlayer(ServerConnection server, ProxyChannel.Request request) {
        String target = request.as(ConnectPlayer.class).server();
        boolean known = servers.connect(server.getPlayer(), target);
        return CompletableFuture.completedFuture(known ? new Reply(200, "{}") : Reply.UNAVAILABLE);
    }

    private CompletableFuture<Reply> createCheck(ServerConnection server, ProxyChannel.Request request) {
        String asker = server.getServerInfo().getName();
        CreateCheck check = request.as(CreateCheck.class);
        boolean asksForItself = server.getPlayer().getUniqueId().equals(check.playerUuid());
        Player player = asksForItself ? server.getPlayer() : servers.player(check.playerUuid(), asker);
        if (player == null) {
            return refused(texts.plain("not-on-server"));
        }
        CreateCheck named = new CreateCheck(
                player.getUsername(), player.getUniqueId(), check.moderatorId(), check.again(), check.hold());
        // before the answer: the game server holds the player as soon as it has it
        return forward(server, request.withBody(GSON.toJson(named))).thenApply(reply -> {
            if (reply.ok()) {
                holds.created(reply.as(CreatedCheck.class).id(), asker);
            }
            return reply;
        });
    }

    private CompletableFuture<Reply> releaseCheck(ServerConnection server, ProxyChannel.Request request) {
        ReleaseCheck release = request.as(ReleaseCheck.class);
        UUID check = release.checkId();
        String asker = server.getServerInfo().getName();
        boolean fromQueue = release.reason().equals(ReleaseCheck.RELEASED) && holds.queued(check);
        if (holds.foreign(check, asker) && !fromQueue) {
            return refused(FOREIGN);
        }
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

    private CompletableFuture<Reply> ownCheck(ServerConnection server, ProxyChannel.Request request) {
        UUID check = request.as(CheckRef.class).checkId();
        return holds.foreign(check, server.getServerInfo().getName()) ? refused(FOREIGN) : forward(server, request);
    }

    // the link and the code are for the moderator, not for the game server
    private CompletableFuture<Reply> addMember(ServerConnection server, ProxyChannel.Request request) {
        return forward(server, request).thenApply(reply -> {
            String url = reply.ok() ? reply.as(AddedMember.class).url() : null;
            if (url == null) {
                return reply;
            }
            server.getPlayer().sendMessage(texts.get("link").clickEvent(ClickEvent.openUrl(url)));
            return SHOWN;
        });
    }

    private CompletableFuture<Reply> loginMember(ServerConnection server, ProxyChannel.Request request) {
        return forward(server, request).thenApply(reply -> {
            if (!reply.ok()) {
                return reply;
            }
            String code = Objects.requireNonNull(reply.as(LoginCode.class).code(), "code");
            Component copied = Component.text(code).clickEvent(ClickEvent.copyToClipboard(code));
            server.getPlayer()
                    .sendMessage(texts.get("login-code")
                            .replaceText(text -> text.matchLiteral("<code>").replacement(copied)));
            return SHOWN;
        });
    }

    private static CompletableFuture<Reply> refused(String message) {
        ApiError error = new ApiError("forbidden", message, null);
        return CompletableFuture.completedFuture(new Reply(403, GSON.toJson(error)));
    }

    // the limit is only here: the proxy lets a player go even when the backend is not asked
    private CompletableFuture<Reply> forward(ServerConnection server, ProxyChannel.Request request) {
        String asker = server.getServerInfo().getName();
        int count = limit.count(asker, request.action());
        if (count <= RequestLimit.PER_MINUTE) {
            return send(server, request);
        }
        if (count == RequestLimit.PER_MINUTE + 1) {
            logger.warn("Too many requests from {}", asker);
        }
        return CompletableFuture.completedFuture(TOO_MANY);
    }

    CompletableFuture<Reply> send(ServerConnection server, ProxyChannel.Request request) {
        CheatHunter cheatHunter = running.get();
        if (cheatHunter == null) {
            return CompletableFuture.completedFuture(Reply.UNAVAILABLE);
        }
        return cheatHunter.call(
                new VelocityPlayer(server.getPlayer()), request.action(), request.language(), request.body());
    }
}

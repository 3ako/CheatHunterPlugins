package ch.zako.cheathunter.core.backend;

import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.api.RecentlyCheckedException;
import ch.zako.cheathunter.api.StartedCheck;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.backend.message.AddMember;
import ch.zako.cheathunter.core.backend.message.AddedMember;
import ch.zako.cheathunter.core.backend.message.ApiError;
import ch.zako.cheathunter.core.backend.message.AskedVersion;
import ch.zako.cheathunter.core.backend.message.AttentionCheck;
import ch.zako.cheathunter.core.backend.message.CheckRef;
import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.core.backend.message.ClaimCheck;
import ch.zako.cheathunter.core.backend.message.ClaimedCheck;
import ch.zako.cheathunter.core.backend.message.ConnectPlayer;
import ch.zako.cheathunter.core.backend.message.CreateCheck;
import ch.zako.cheathunter.core.backend.message.CreatedCheck;
import ch.zako.cheathunter.core.backend.message.HeldElsewhere;
import ch.zako.cheathunter.core.backend.message.LoginCode;
import ch.zako.cheathunter.core.backend.message.MemberRef;
import ch.zako.cheathunter.core.backend.message.PlaceCheck;
import ch.zako.cheathunter.core.backend.message.RecentCheck;
import ch.zako.cheathunter.core.backend.message.ReleaseCheck;
import ch.zako.cheathunter.core.backend.message.VersionStatus;
import ch.zako.cheathunter.core.config.PluginVersion;
import ch.zako.cheathunter.core.event.EventBus;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import jakarta.annotation.Nullable;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BackendApi {
    private static final Gson GSON = new Gson();

    Transport transport;
    EventBus events;

    @Getter
    @Accessors(fluent = true)
    ResultWatch results;

    public BackendApi(Transport transport, EventBus events) {
        this.transport = transport;
        this.events = events;
        results = new ResultWatch(this::checkStatus, events);
    }

    public CompletableFuture<StartedCheck> startCheck(PlatformPlayer player, @Nullable PlatformPlayer moderator) {
        return startCheck(player, moderator, false, false);
    }

    // again: even if this nick was checked a short time ago; hold: until releaseCheck
    public CompletableFuture<StartedCheck> startCheck(
            PlatformPlayer player, @Nullable PlatformPlayer moderator, boolean again, boolean hold) {
        if (!events.fireStart(player, moderator)) {
            return CompletableFuture.failedFuture(new IllegalStateException("check cancelled by a plugin"));
        }
        CreateCheck check = new CreateCheck(
                player.nick(),
                player.id(),
                moderator == null ? null : moderator.id(),
                again ? true : null,
                hold ? true : null);
        return transport
                .call(moderator == null ? player : moderator, Action.CREATE_CHECK, GSON.toJson(check))
                .thenApply(reply -> {
                    refuseRecent(reply, player);
                    return results.add(read(reply, CreatedCheck.class), player, moderator);
                });
    }

    private static void refuseRecent(Reply reply, PlatformPlayer player) {
        RecentCheck recent = conflict(reply, "check_player_recent", RecentCheck.class);
        if (recent != null) {
            throw new RecentlyCheckedException(player.nick(), recent.ago(), recent.minutes(), recent.page());
        }
    }

    // false: the check is already over, its report stays
    public CompletableFuture<Boolean> cancelCheck(UUID check) {
        return transport
                .call(null, Action.CANCEL_CHECK, GSON.toJson(new CheckRef(check)))
                .thenApply(reply -> {
                    if (reply.status() == 409) {
                        return false;
                    }
                    read(reply, JsonObject.class);
                    return true;
                });
    }

    // RefusedException: no use to ask again
    public CompletableFuture<Void> releaseCheck(UUID check, String reason) {
        return transport
                .call(null, Action.RELEASE_CHECK, GSON.toJson(new ReleaseCheck(check, reason)))
                .thenAccept(reply -> {
                    // the backend soon deletes a cancelled check
                    if (reply.status() == 404) {
                        return;
                    }
                    readFinal(reply);
                });
    }

    // the first reason stays. RefusedException: no use to ask again
    public CompletableFuture<Void> askForModerator(UUID check, String reason) {
        return transport
                .call(null, Action.ASK_FOR_MODERATOR, GSON.toJson(new AttentionCheck(check, reason)))
                .thenAccept(BackendApi::readFinal);
    }

    // the nick of another moderator who has the player, null: this one has. Again: keeps the player
    public CompletableFuture<String> claim(UUID check, PlatformPlayer moderator) {
        ClaimCheck claim = new ClaimCheck(check, moderator.id(), moderator.nick());
        return transport.call(moderator, Action.CLAIM_CHECK, GSON.toJson(claim)).thenApply(reply -> {
            ClaimedCheck other = conflict(reply, "check_claimed", ClaimedCheck.class);
            if (other != null) {
                return other.moderatorName();
            }
            read(reply, JsonObject.class);
            return null;
        });
    }

    public CompletableFuture<Void> unclaim(UUID check, PlatformPlayer moderator) {
        return call(moderator, Action.UNCLAIM_CHECK, new ClaimCheck(check, moderator.id(), null), JsonObject.class)
                .thenAccept(done -> {});
    }

    public CompletableFuture<Void> place(UUID check, @Nullable String server) {
        return call(null, Action.PLACE_CHECK, new PlaceCheck(check, server), JsonObject.class)
                .thenAccept(done -> {});
    }

    // done by the proxy itself, for the asking player
    public CompletableFuture<Void> connect(PlatformPlayer player, String server) {
        return call(player, Action.CONNECT_PLAYER, new ConnectPlayer(server), JsonObject.class)
                .thenAccept(done -> {});
    }

    // done by the proxy itself: this server holds the player from now on
    public CompletableFuture<Void> hold(PlatformPlayer player) {
        return call(player, Action.HOLD_PLAYER, new JsonObject(), HeldElsewhere.class)
                .thenAccept(done -> {});
    }

    // answered by the proxy itself. An older one names all checks that other servers hold
    public CompletableFuture<Boolean> heldElsewhere(UUID check) {
        return call(null, Action.HOLD_PLAYER, new CheckRef(check), HeldElsewhere.class)
                .thenApply(elsewhere -> elsewhere.checks().contains(check));
    }

    public CompletableFuture<CheckStatus> checkStatus(UUID check) {
        return call(null, Action.GET_CHECK, new CheckRef(check), CheckStatus.class)
                .thenApply(status -> {
                    Objects.requireNonNull(status.status(), "status");
                    return status;
                });
    }

    public CompletableFuture<AddedMember> addModerator(PlatformPlayer moderator) {
        AddMember member = new AddMember(moderator.id(), moderator.nick(), "moderator");
        return call(moderator, Action.ADD_MEMBER, member, AddedMember.class);
    }

    // false: not a moderator, or the site has removal off for this game server
    public CompletableFuture<Boolean> removeModerator(PlatformPlayer moderator) {
        return transport
                .call(moderator, Action.REMOVE_MODERATOR, GSON.toJson(new MemberRef(moderator.id())))
                .thenApply(reply -> {
                    if (reply.status() == ModeratorRemoval.NOT_WATCHED) {
                        return false;
                    }
                    read(reply, JsonObject.class);
                    return true;
                });
    }

    public CompletableFuture<LoginCode> loginCode(PlatformPlayer moderator) {
        return call(moderator, Action.LOGIN_MEMBER, new MemberRef(moderator.id()), LoginCode.class)
                .thenApply(login -> {
                    if (!login.shown()) {
                        Objects.requireNonNull(login.code(), "code");
                    }
                    return login;
                });
    }

    CompletableFuture<VersionStatus> versionStatus(@Nullable PlatformPlayer asker) {
        return call(asker, Action.CHECK_VERSION, new AskedVersion(PluginVersion.CURRENT), VersionStatus.class);
    }

    private <T> CompletableFuture<T> call(
            @Nullable PlatformPlayer asker, Action action, Object body, Class<? extends T> answer) {
        return transport.call(asker, action, GSON.toJson(body)).thenApply(reply -> read(reply, answer));
    }

    // null: no final answer, worth asking again
    @Nullable public static RefusedException refusal(Throwable error) {
        return error.getCause() instanceof RefusedException refused ? refused : null;
    }

    @Nullable private static <T> T conflict(Reply reply, String code, Class<T> params) {
        if (reply.status() != 409) {
            return null;
        }
        ApiError error = reply.as(ApiError.class);
        return code.equals(error.code()) && error.params() != null ? GSON.fromJson(error.params(), params) : null;
    }

    private static void readFinal(Reply reply) {
        if (reply.status() == 429 || reply.status() >= 500) {
            throw new IllegalStateException("status " + reply.status());
        }
        read(reply, JsonObject.class);
    }

    private static <T> T read(Reply reply, Class<? extends T> answer) {
        if (reply.status() != 200) {
            ApiError error = reply.as(ApiError.class);
            throw new RefusedException(error.code(), Objects.requireNonNull(error.message(), "message"));
        }
        return reply.as(answer);
    }

    @Getter
    @Accessors(fluent = true)
    public static class RefusedException extends RuntimeException {
        private final @Nullable String code;

        public RefusedException(@Nullable String code, String message) {
            super(message);
            this.code = code;
        }
    }
}

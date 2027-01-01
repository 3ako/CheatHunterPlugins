package ch.zako.cheathunter.paper.backend;

import ch.zako.cheathunter.api.PlatformPlayer;
import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.backend.BackendHttp;
import ch.zako.cheathunter.core.backend.BackendHttp.Reply;
import ch.zako.cheathunter.core.backend.Transport;
import ch.zako.cheathunter.core.hold.HeldCheck;
import ch.zako.cheathunter.core.hold.HoldUpdate;
import ch.zako.cheathunter.core.proxy.ProxyChannel;
import ch.zako.cheathunter.core.queue.QueueUpdate;
import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.procedure.Procedure;
import com.google.gson.JsonParseException;
import jakarta.annotation.Nullable;
import java.time.DateTimeException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ProxyTransport implements Transport, PluginMessageListener {
    // longer than the proxy itself waits for the backend
    private static final long TIMEOUT_SECONDS = BackendHttp.TIMEOUT.toSeconds() + 2;

    Plugin plugin;
    String language;
    Procedure procedure;
    Consumer<QueueUpdate> queue;

    @NonFinal
    boolean proxyAnswers;

    // came before the first answer
    @NonFinal
    @Nullable QueueUpdate early;

    Map<UUID, CompletableFuture<Reply>> waiting = new ConcurrentHashMap<>();

    @Override
    public CompletableFuture<Reply> call(@Nullable PlatformPlayer asker, Action action, String body) {
        // the proxy is reached only through a player's connection
        Player carrier = asker == null
                ? Bukkit.getOnlinePlayers().stream()
                        .filter(ProxyTransport::reachesProxy)
                        .findFirst()
                        .orElse(null)
                : ((PaperPlayer) asker).player();
        if (carrier == null) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("no player online to reach the proxy through"));
        }
        if (!reachesProxy(carrier)) {
            plugin.getSLF4JLogger().warn("No CheatHunter plugin with a server key on the proxy");
            return CompletableFuture.failedFuture(new IllegalStateException("no plugin on the proxy"));
        }
        UUID id = UUID.randomUUID();
        CompletableFuture<Reply> reply = new CompletableFuture<>();
        waiting.put(id, reply);
        carrier.sendPluginMessage(
                plugin, ProxyChannel.ID, ProxyChannel.encode(new ProxyChannel.Request(id, action, language, body)));
        return reply.orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS).whenComplete((done, error) -> waiting.remove(id));
    }

    static boolean reachesProxy(Player player) {
        return player.getListeningPluginChannels().contains(ProxyChannel.ID);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] data) {
        if (data.length == 0) {
            procedure.clientStarted(player.getUniqueId());
            return;
        }
        Message message = decode(data);
        if (message == null) {
            return;
        }
        if (message.queue() != null) {
            show(message.queue());
        } else if (message.answer() != null) {
            answered(message.answer());
        } else if (message.held().allowedThrough(player.getUniqueId())) {
            procedure.update(message.held());
        }
    }

    // null: garbage. Not logged: a client can send it at will and would flood the log
    @Nullable private static Message decode(byte[] data) {
        try {
            QueueUpdate queue = ProxyChannel.decode(data, QueueUpdate.class);
            if (queue != null && queue.queue() != null) {
                queue.validate();
                return new Message(queue, null, null);
            }
            ProxyChannel.Answer answer = ProxyChannel.decode(data, ProxyChannel.Answer.class);
            if (answer != null && answer.id() != null) {
                return new Message(null, answer, null);
            }
            HoldUpdate held = ProxyChannel.decode(data, HoldUpdate.class);
            if (held != null && held.checks() != null) {
                held.checks().forEach(HeldCheck::validate);
            }
            return held == null ? null : new Message(null, null, held);
        } catch (JsonParseException | DateTimeException | NullPointerException | IllegalArgumentException e) {
            return null;
        }
    }

    private void answered(ProxyChannel.Answer answer) {
        CompletableFuture<Reply> reply = waiting.get(answer.id());
        if (reply == null) {
            return;
        }
        proxyAnswers = true;
        if (early != null) {
            queue.accept(early);
            early = null;
        }
        reply.complete(new Reply(answer.status(), answer.body()));
    }

    // a proxy without the plugin lets clients write here, but it answers nothing
    private void show(QueueUpdate update) {
        if (proxyAnswers) {
            queue.accept(update);
        } else {
            early = update;
        }
    }

    // one of them
    private record Message(
            @Nullable QueueUpdate queue,
            @Nullable ProxyChannel.Answer answer,
            @Nullable HoldUpdate held) {}
}

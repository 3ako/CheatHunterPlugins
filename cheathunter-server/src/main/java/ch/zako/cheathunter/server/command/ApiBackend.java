package ch.zako.cheathunter.server.command;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.server.platform.Sender;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.procedure.CheckBackend;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ApiBackend implements CheckBackend {
    BackendApi api;
    Replies replies;

    @Override
    public void cancel(Sender asker, UUID check) {
        replies.answer(asker, api.cancelCheck(check), cancelled -> {});
    }

    @Override
    public CompletableFuture<Void> release(UUID check, String reason) {
        return api.releaseCheck(check, reason);
    }

    @Override
    public CompletableFuture<Boolean> elsewhere(UUID check) {
        return api.checksElsewhere(null).thenApply(checks -> checks.contains(check));
    }

    @Override
    public CompletableFuture<CheckStatus> status(UUID check) {
        return api.checkStatus(check);
    }

    @Override
    public CompletableFuture<Void> askForModerator(UUID check, String reason) {
        return api.askForModerator(check, reason);
    }

    @Override
    public CompletableFuture<String> claim(UUID check, ServerPlayer moderator) {
        return api.claim(check, moderator);
    }
}

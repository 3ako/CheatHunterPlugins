package ch.zako.cheathunter.core.hold;

import ch.zako.cheathunter.core.backend.message.FailureCode;
import com.google.gson.annotations.SerializedName;
import jakarta.annotation.Nullable;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

public record HeldCheck(
        UUID checkId,
        String playerNick,
        @Nullable UUID playerUuid,
        // null: an automatic check; other plugins may send something else than a UUID
        @Nullable String moderatorId,
        @Nullable String moderatorName,
        String createdAt,
        String url,
        @Nullable String code,
        // null: a state this version does not know
        @Nullable Client client,
        @Nullable String failureCode,
        @Nullable String earlierUrl,
        // null: not in the game or not known
        @Nullable String server,
        // null: nobody has to come
        @Nullable Attention attention,
        // null: nobody has taken the player
        @Nullable Claim claim,
        // the client broke off a moment ago and may still come back. An older backend does not tell
        boolean clientAway) {
    // VARCHAR(255) in the check log
    private static final int MAX_NAME = 255;

    public HeldCheck {
        moderatorName = name(moderatorName);
    }

    // goes to the log of the server as well
    @Nullable private static String name(@Nullable String name) {
        if (name == null) {
            return null;
        }
        String clean = name.replaceAll("\\p{C}", "");
        return clean.substring(0, Math.min(clean.length(), MAX_NAME));
    }

    // read from the network
    public void validate() {
        Objects.requireNonNull(checkId, "checkId");
        Objects.requireNonNull(playerNick, "playerNick");
        Objects.requireNonNull(url, "url");
        OffsetDateTime.parse(createdAt);
        if (attention != null) {
            attention.validate();
        }
        if (claim != null) {
            claim.validate();
        }
    }

    public boolean of(UUID id, String nick) {
        return playerUuid == null ? playerNick.equalsIgnoreCase(nick) : playerUuid.equals(id);
    }

    public boolean pcRecentlyChecked() {
        return FailureCode.pcRecentlyChecked(failureCode);
    }

    public boolean cancelled() {
        return FailureCode.cancelled(failureCode);
    }

    public record Attention(String reason, String at) {
        public static final String CANT_DOWNLOAD = "cant_download";
        public static final String BROKE_OFF = "broke_off";
        public static final String TIMED_OUT = "timed_out";

        void validate() {
            Objects.requireNonNull(reason, "reason");
            OffsetDateTime.parse(at);
        }
    }

    // at stays when the claim is renewed
    public record Claim(
            String moderatorId,
            String moderatorName,
            @Nullable String at) {
        public Claim {
            moderatorName = name(moderatorName);
        }

        public void validate() {
            Objects.requireNonNull(moderatorId, "moderatorId");
            Objects.requireNonNull(moderatorName, "moderatorName");
        }

        // null: another plugin may send something else than a UUID
        @Nullable public UUID moderator() {
            try {
                return UUID.fromString(moderatorId);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        public boolean by(UUID moderator) {
            return moderatorId.equals(moderator.toString());
        }
    }

    public enum Client {
        @SerializedName("waiting")
        WAITING,
        @SerializedName("connected")
        CONNECTED,
        @SerializedName("lost")
        LOST,
        @SerializedName("done")
        DONE,
        @SerializedName("failed")
        FAILED
    }
}

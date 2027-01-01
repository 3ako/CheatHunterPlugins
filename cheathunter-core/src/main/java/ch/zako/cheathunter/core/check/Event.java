package ch.zako.cheathunter.core.check;

import com.google.gson.annotations.SerializedName;
import jakarta.annotation.Nullable;
import java.util.UUID;

record Event(
        Type type,
        UUID checkId,
        @Nullable String server,
        @Nullable String ipHash) {
    enum Type {
        @SerializedName("player.online")
        PLAYER_ONLINE,
        @SerializedName("player.offline")
        PLAYER_OFFLINE,
        @SerializedName("burst.started")
        BURST_STARTED,
        @SerializedName("burst.finished")
        BURST_FINISHED
    }
}

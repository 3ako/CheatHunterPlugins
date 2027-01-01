package ch.zako.cheathunter.core.backend;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

public enum Action {
    @SerializedName("check.create")
    CREATE_CHECK,
    @SerializedName("check.get")
    GET_CHECK,
    @SerializedName("check.cancel")
    CANCEL_CHECK,
    @SerializedName("check.release")
    RELEASE_CHECK,
    @SerializedName("check.attention")
    ASK_FOR_MODERATOR,
    @SerializedName("check.claim")
    CLAIM_CHECK,
    @SerializedName("check.unclaim")
    UNCLAIM_CHECK,
    @SerializedName("check.place")
    PLACE_CHECK,
    @SerializedName("member.add")
    ADD_MEMBER,
    @SerializedName("member.login")
    LOGIN_MEMBER,
    @SerializedName("plugin.version")
    CHECK_VERSION,
    @SerializedName("moderator.watch")
    WATCH_MODERATORS,
    @SerializedName("moderator.remove")
    REMOVE_MODERATOR,
    // answered by the proxy: this game server holds the asking player from now on, the checks of the player follow
    @SerializedName("checks.held")
    HOLD_PLAYER,
    // done by the proxy: the asking player goes to another server
    @SerializedName("player.connect")
    CONNECT_PLAYER;

    private static final Gson GSON = new Gson();

    // in the address of a request and between the servers
    public String wireName() {
        return GSON.toJsonTree(this).getAsString();
    }
}

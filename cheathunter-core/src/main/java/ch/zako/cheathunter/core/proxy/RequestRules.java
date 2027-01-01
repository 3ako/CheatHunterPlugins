package ch.zako.cheathunter.core.proxy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import jakarta.annotation.Nullable;
import java.util.UUID;
import lombok.experimental.UtilityClass;

@UtilityClass
public class RequestRules {
    // a game server speaks only for the player it asks through; the parsed body goes on, so no field is read twice.
    // null: forbidden
    @Nullable public ProxyChannel.Request check(ProxyChannel.Request request, UUID player) {
        if (request.action() == null) {
            return null;
        }
        JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
        boolean allowed = switch (request.action()) {
            // no moderator: an automatic check goes through the checked player
            case CREATE_CHECK -> has(body, body.has("moderatorId") ? "moderatorId" : "playerUuid", player.toString());
            case LOGIN_MEMBER -> has(body, "id", player.toString());
            case ADD_MEMBER -> has(body, "id", player.toString()) && has(body, "role", "moderator");
            case CHECK_VERSION -> body.size() == 1 && body.has("version");
            // names no player: the backend refuses a check of another project
            case GET_CHECK, CANCEL_CHECK -> body.size() == 1 && body.has("checkId");
            case RELEASE_CHECK, ASK_FOR_MODERATOR -> body.size() == 2 && body.has("checkId") && body.has("reason");
            case CLAIM_CHECK ->
                body.size() == 3
                        && body.has("checkId")
                        && body.has("moderatorName")
                        && has(body, "moderatorId", player.toString());
            case UNCLAIM_CHECK ->
                body.size() == 2 && body.has("checkId") && has(body, "moderatorId", player.toString());
            // the proxy itself does it for the asking player, whoever the body names
            case HOLD_PLAYER, CONNECT_PLAYER, REMOVE_MODERATOR -> true;
            // only the proxy tells and asks this
            case PLACE_CHECK, WATCH_MODERATORS -> false;
        };
        return allowed ? request.withBody(body.toString()) : null;
    }

    private static boolean has(JsonObject body, String field, String value) {
        return new JsonPrimitive(value).equals(body.get(field));
    }
}

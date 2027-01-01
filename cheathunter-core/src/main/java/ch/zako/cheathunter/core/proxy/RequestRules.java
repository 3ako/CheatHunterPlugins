package ch.zako.cheathunter.core.proxy;

import ch.zako.cheathunter.core.backend.Action;
import ch.zako.cheathunter.core.hold.HeldCheck;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import jakarta.annotation.Nullable;
import java.util.Set;
import java.util.UUID;
import lombok.experimental.UtilityClass;

@UtilityClass
public class RequestRules {
    private final Set<String> CREATE_FIELDS = Set.of("playerNick", "playerUuid", "moderatorId", "again", "hold");
    private final Set<String> RELEASE_REASONS =
            Set.of("released", "uploaded", "timed_out", "confessed", "no_moderator", "left", "pc_recently_checked");
    private final Set<String> CALL_REASONS =
            Set.of(HeldCheck.Attention.CANT_DOWNLOAD, HeldCheck.Attention.BROKE_OFF, HeldCheck.Attention.TIMED_OUT);

    // a game server speaks only for the player it asks through; the parsed body goes on, so no field is read twice.
    // null: forbidden
    @Nullable public ProxyChannel.Request check(ProxyChannel.Request request, UUID player, String nick) {
        if (request.action() == null) {
            return null;
        }
        JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
        boolean allowed = switch (request.action()) {
            // no moderator: an automatic check goes through the checked player
            case CREATE_CHECK ->
                CREATE_FIELDS.containsAll(body.keySet())
                        && has(body, body.has("moderatorId") ? "moderatorId" : "playerUuid", player.toString());
            case LOGIN_MEMBER -> body.size() == 1 && has(body, "id", player.toString());
            case ADD_MEMBER ->
                body.size() == 3
                        && body.has("name")
                        && has(body, "id", player.toString())
                        && has(body, "role", "moderator");
            case CHECK_VERSION -> body.size() == 1 && body.has("version");
            // names no player: the backend refuses a check of another project
            case GET_CHECK, CANCEL_CHECK -> body.size() == 1 && body.has("checkId");
            case RELEASE_CHECK -> body.size() == 2 && body.has("checkId") && oneOf(body, "reason", RELEASE_REASONS);
            case ASK_FOR_MODERATOR -> body.size() == 2 && body.has("checkId") && oneOf(body, "reason", CALL_REASONS);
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
        if (!allowed) {
            return null;
        }
        if (request.action() == Action.ADD_MEMBER) {
            body.addProperty("name", nick);
        } else if (request.action() == Action.CLAIM_CHECK) {
            body.addProperty("moderatorName", nick);
        }
        return request.withBody(body.toString());
    }

    private static boolean has(JsonObject body, String field, String value) {
        return new JsonPrimitive(value).equals(body.get(field));
    }

    private static boolean oneOf(JsonObject body, String field, Set<String> values) {
        JsonElement value = body.get(field);
        return value != null && value.isJsonPrimitive() && values.contains(value.getAsString());
    }
}

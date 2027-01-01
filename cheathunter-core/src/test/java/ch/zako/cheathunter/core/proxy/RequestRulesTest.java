package ch.zako.cheathunter.core.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.zako.cheathunter.api.event.CheckEndEvent;
import ch.zako.cheathunter.core.backend.Action;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class RequestRulesTest {
    private static final UUID PLAYER = new UUID(1, 2);
    private static final UUID OTHER = new UUID(3, 4);

    @Test
    void aServerSpeaksOnlyForThePlayerItAsksThrough() {
        assertNull(allowed("check.list", "{'checkId':'" + OTHER + "'}"));
        assertNotNull(allowed("check.get", "{'checkId':'" + OTHER + "'}"));
        assertNull(allowed("check.get", "{'checkId':'" + OTHER + "','id':'" + OTHER + "'}"));
        assertNotNull(allowed("check.create", "{'moderatorId':'" + PLAYER + "','playerUuid':'" + OTHER + "'}"));
        assertNotNull(allowed("check.create", "{'moderatorId':'" + PLAYER + "','again':true}"));
        assertNull(allowed("check.create", "{'moderatorId':'" + OTHER + "'}"));
        assertNotNull(allowed("check.create", "{'playerUuid':'" + PLAYER + "'}"));
        assertNull(allowed("check.create", "{'playerUuid':'" + OTHER + "'}"));
        assertNull(allowed("check.create", "{'moderatorId':null,'playerUuid':'" + PLAYER + "'}"));
        assertNotNull(allowed("member.login", "{'id':'" + PLAYER + "'}"));
        assertNull(allowed("member.login", "{'id':'" + OTHER + "'}"));
        assertNotNull(allowed("member.add", "{'id':'" + PLAYER + "','name':'x','role':'moderator'}"));
        assertNull(allowed("member.add", "{'id':'" + PLAYER + "','name':'x','role':'admin'}"));
        assertNull(allowed("member.add", "{'id':'" + OTHER + "','name':'x','role':'moderator'}"));
        assertNotNull(allowed("check.cancel", "{'checkId':'" + OTHER + "'}"));
        assertNull(allowed("check.cancel", "{'checkId':'" + OTHER + "','id':'" + OTHER + "'}"));
        assertNotNull(allowed("check.release", "{'checkId':'" + OTHER + "','reason':'released'}"));
        assertNull(allowed("check.release", "{'checkId':'" + OTHER + "','reason':'released','id':1}"));
        assertNotNull(allowed("check.attention", "{'checkId':'" + OTHER + "','reason':'broke_off'}"));
        String claim = "{'checkId':'" + OTHER + "','moderatorName':'Mod','moderatorId':'";
        assertNotNull(allowed("check.claim", claim + PLAYER + "'}"));
        assertNull(allowed("check.claim", claim + OTHER + "'}"));
        assertNotNull(allowed("check.unclaim", "{'checkId':'" + OTHER + "','moderatorId':'" + PLAYER + "'}"));
        assertNull(allowed("check.unclaim", "{'checkId':'" + OTHER + "','moderatorId':'" + OTHER + "'}"));
        assertNull(allowed("check.place", "{'checkId':'" + OTHER + "','server':'a'}"));
        assertNull(allowed("moderator.watch", "{}"));
        assertNotNull(allowed("plugin.version", "{'version':'1.0.0'}"));
        assertNull(allowed("plugin.version", "{'version':'1.0.0','id':1}"));
        assertNotNull(allowed("moderator.remove", "{'id':'" + PLAYER + "'}"));
        assertNull(allowed("member.remove", "{'id':'" + PLAYER + "'}"));
    }

    @Test
    void onlyKnownFieldsAndReasonsPass() {
        assertNull(allowed("check.create", "{'playerUuid':'" + PLAYER + "','other':1}"));
        assertNull(allowed("member.login", "{'id':'" + PLAYER + "','other':1}"));
        assertNull(allowed("member.add", "{'id':'" + PLAYER + "','name':'x','role':'moderator','other':1}"));
        assertNull(allowed("check.release", "{'checkId':'" + OTHER + "','reason':'other'}"));
        assertNull(allowed("check.release", "{'checkId':'" + OTHER + "','reason':{}}"));
        assertNull(allowed("check.attention", "{'checkId':'" + OTHER + "','reason':'released'}"));
        for (CheckEndEvent.Reason reason : CheckEndEvent.Reason.values()) {
            String name = reason.name().toLowerCase(Locale.ROOT);
            assertNotNull(allowed("check.release", "{'checkId':'" + OTHER + "','reason':'" + name + "'}"), name);
        }
    }

    @Test
    void theNickIsTheOneTheProxyKnows() {
        String added = allowed("member.add", "{'id':'" + PLAYER + "','name':'Other','role':'moderator'}");
        assertTrue(added.contains("\"name\":\"Steve\""), added);
        String claimed = allowed(
                "check.claim", "{'checkId':'" + OTHER + "','moderatorName':'Other','moderatorId':'" + PLAYER + "'}");
        assertTrue(claimed.contains("\"moderatorName\":\"Steve\""), claimed);
    }

    @Test
    void aRepeatedFieldDoesNotReachTheBackend() {
        assertEquals(
                "{\"id\":\"" + PLAYER + "\"}", allowed("member.login", "{'id':'" + OTHER + "','id':'" + PLAYER + "'}"));
    }

    @Test
    void theNamesBetweenTheServersStay() {
        List<String> names = List.of(
                "check.create",
                "check.get",
                "check.cancel",
                "check.release",
                "check.attention",
                "check.claim",
                "check.unclaim",
                "check.place",
                "member.add",
                "member.login",
                "plugin.version",
                "moderator.watch",
                "moderator.remove",
                "checks.held",
                "player.connect");
        assertEquals(names, Stream.of(Action.values()).map(Action::wireName).toList());
        for (String name : names) {
            ProxyChannel.Request request = request(name, "{}");
            assertTrue(new String(ProxyChannel.encode(request)).contains("\"action\":\"" + name + "\""));
        }
        assertNull(request("check.later", "{}").action());
    }

    private static String allowed(String action, String body) {
        ProxyChannel.Request allowed = RequestRules.check(request(action, body), PLAYER, "Steve");
        return allowed == null ? null : allowed.body();
    }

    private static ProxyChannel.Request request(String action, String body) {
        JsonObject json = new JsonObject();
        json.addProperty("id", OTHER.toString());
        json.addProperty("action", action);
        json.addProperty("language", "en");
        json.addProperty("body", body.replace('\'', '"'));
        return ProxyChannel.decode(json.toString().getBytes(StandardCharsets.UTF_8), ProxyChannel.Request.class);
    }
}

package ch.zako.cheathunter.core.hold;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

class HeldCheckTest {
    @Test
    void theNameOfAModeratorFitsTheLogs() {
        String name = "Mod\\n" + "x".repeat(300);
        HeldCheck check = new Gson()
                .fromJson("{'moderatorName':'" + name + "','claim':{'moderatorName':'" + name + "'}}", HeldCheck.class);
        String clean = "Mod" + "x".repeat(252);
        assertEquals(clean, check.moderatorName());
        assertEquals(clean, check.claim().moderatorName());
    }
}

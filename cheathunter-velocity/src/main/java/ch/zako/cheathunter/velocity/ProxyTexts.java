package ch.zako.cheathunter.velocity;

import ch.zako.cheathunter.core.config.YamlFiles;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class ProxyTexts {
    Path directory;
    Supplier<String> language;

    Component get(String text) {
        return MiniMessage.miniMessage().deserialize(plain(text));
    }

    @SneakyThrows(IOException.class)
    String plain(String text) {
        String file = "en".equals(language.get()) ? "lang/en.yml" : "lang/ru.yml";
        return YamlFiles.read(directory, file).node(text).getString("");
    }
}

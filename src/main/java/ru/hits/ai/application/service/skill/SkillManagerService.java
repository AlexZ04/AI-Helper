package ru.hits.ai.application.service.skill;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import ru.hits.ai.application.models.skill.SkillMetadata;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;

@Slf4j
@Service
public class SkillManagerService {

    private static final String SKILL_FILE = "SKILL.md";
    private static final String FRONT_MATTER_DELIMITER = "---";
    private static final Pattern SKILL_NAME = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    private final Map<String, SkillMetadata> catalog = new TreeMap<>();

    @Value("${ai-helper.agent.skills-directory}")
    private Path skillsDirectory;

    @PostConstruct
    void discoverSkills() throws IOException {
        skillsDirectory = skillsDirectory.toAbsolutePath().normalize();
        if (!Files.isDirectory(skillsDirectory, LinkOption.NOFOLLOW_LINKS)) {
            log.warn("Каталог навыков недоступен: {}", skillsDirectory);
            return;
        }

        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        var yaml = new Yaml(new SafeConstructor(options));

        try (var entries = Files.newDirectoryStream(skillsDirectory)) {
            for (Path directory : entries) {
                if (Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                    discoverSkill(directory, yaml);
                }
            }
        }
        log.info("Найдено навыков: {}", catalog.size());
    }

    public List<SkillMetadata> getSkills() {
        return List.copyOf(catalog.values());
    }

    public Optional<String> loadSkill(String name) throws IOException {
        if (!catalog.containsKey(name)) {
            return Optional.empty();
        }

        Path file = findSkillFile(skillsDirectory.resolve(name));
        if (file == null) {
            return Optional.empty();
        }
        return Optional.of(Files.readString(file));
    }

    private void discoverSkill(Path directory, Yaml yaml) {
        String name = directory.getFileName().toString();
        try {
            Path file = findSkillFile(directory);
            if (file == null) {
                return;
            }
            try (BufferedReader reader = Files.newBufferedReader(file)) {
                SkillMetadata metadata = readMetadata(name, reader, yaml);
                catalog.put(name, metadata);
            }
        } catch (IOException | YAMLException | IllegalArgumentException failure) {
            log.warn("Пропущен навык {}: {}", name, failure instanceof YAMLException
                    ? "некорректный YAML" : failure.getMessage());
        }
    }

    private Path findSkillFile(Path directory) throws IOException {
        Path file = directory.resolve(SKILL_FILE);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(directory)) {
            return null;
        }

        Path resolved = file.toRealPath();
        Path expected = skillsDirectory.toRealPath().resolve(directory.getFileName()).resolve(SKILL_FILE);
        return resolved.equals(expected) ? resolved : null;
    }

    private SkillMetadata readMetadata(String directoryName, BufferedReader reader, Yaml yaml) throws IOException {
        String firstLine = reader.readLine();
        if (firstLine == null || !FRONT_MATTER_DELIMITER.equals(firstLine.replaceFirst("^\uFEFF", ""))) {
            throw new IllegalArgumentException("Отсутствует открывающий разделитель YAML.");
        }

        var header = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null && !FRONT_MATTER_DELIMITER.equals(line)) {
            header.append(line).append('\n');
        }
        if (line == null || !(yaml.load(header.toString()) instanceof Map<?, ?> metadata)) {
            throw new IllegalArgumentException("Ожидается YAML-заголовок перед Markdown.");
        }

        if (!(metadata.get("name") instanceof String name) || !directoryName.equals(name)
                || name.length() > 64 || !SKILL_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Некорректное имя навыка или несовпадение с именем каталога.");
        }
        if (!(metadata.get("description") instanceof String description) || !StringUtils.hasText(description)
                || description.codePointCount(0, description.length()) > 1024) {
            throw new IllegalArgumentException("Описание навыка должно содержать от 1 до 1024 символов.");
        }

        while ((line = reader.readLine()) != null) {
            if (StringUtils.hasText(line)) {
                return new SkillMetadata(name, description.strip());
            }
        }
        throw new IllegalArgumentException("Отсутствуют инструкции в Markdown.");
    }
}

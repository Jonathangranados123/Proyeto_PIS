package servicio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class ConsolidadoFrequencyService {

    public Map<String, Integer> countFromConsolidado(Path consolidadoFile) throws IOException {

        if (!Files.exists(consolidadoFile)) {
            throw new IllegalStateException("No existe el archivo: " + consolidadoFile);
        }

        Map<String, Integer> frequency = new HashMap<>();

        try (var lines = Files.lines(consolidadoFile, StandardCharsets.UTF_8)) {
            lines
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(s -> s.toLowerCase(Locale.ROOT))
                    .forEach(word ->
                            frequency.merge(word, 1, Integer::sum)
                    );
        }

        return frequency;
    }

    public void writeAlphabetical(Map<String, Integer> freq, Path output) throws IOException {

        Files.createDirectories(output.getParent());

        Map<String, Integer> sorted = new TreeMap<>(freq);

        try (var writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            for (var entry : sorted.entrySet()) {
                writer.write(entry.getKey() + " " + entry.getValue());
                writer.newLine();
            }
        }
    }

    public void writeByFrequency(Map<String, Integer> freq, Path output) throws IOException {

        Files.createDirectories(output.getParent());

        List<Map.Entry<String, Integer>> sorted =
                freq.entrySet()
                        .stream()
                        .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                        .toList();

        try (var writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            for (var entry : sorted) {
                writer.write(entry.getKey() + " " + entry.getValue());
                writer.newLine();
            }
        }
    }
}
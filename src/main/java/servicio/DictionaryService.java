package servicio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class DictionaryService {

    public static class TokenInfo {
        public int totalOccurrences = 0;
        public int fileCount = 0;
    }

    public Map<String, TokenInfo> buildDictionary(Path wordsDir,
                                                  Map<Path, Double> fileTimes)
            throws IOException {

        Map<String, TokenInfo> dictionary = new HashMap<>();

        try (var files = Files.list(wordsDir)) {

            for (Path file : files.toList()) {

                if (!Files.isRegularFile(file)) continue;

                long startFile = System.nanoTime();

                Set<String> wordsInFile = new HashSet<>();

                try (var lines = Files.lines(file, StandardCharsets.UTF_8)) {

                    lines
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .map(s -> s.toLowerCase(Locale.ROOT))
                            .forEach(word -> {

                                dictionary.putIfAbsent(word, new TokenInfo());
                                TokenInfo info = dictionary.get(word);

                                info.totalOccurrences++;
                                wordsInFile.add(word);
                            });
                }

                // aumentar contador de archivos
                for (String word : wordsInFile) {
                    dictionary.get(word).fileCount++;
                }

                long endFile = System.nanoTime();
                double fileTime =
                        (endFile - startFile) / 1_000_000_000.0;

                fileTimes.put(file, fileTime);
            }
        }

        return dictionary;
    }

    public void writeDictionary(Map<String, TokenInfo> dictionary,
                                Path outputFile) throws IOException {

        Files.createDirectories(outputFile.getParent());

        try (var writer =
                     Files.newBufferedWriter(outputFile,
                             StandardCharsets.UTF_8)) {

            for (var entry : dictionary.entrySet()) {

                writer.write(entry.getKey()
                        + ";"
                        + entry.getValue().totalOccurrences
                        + ";"
                        + entry.getValue().fileCount);

                writer.newLine();
            }
        }
    }
}
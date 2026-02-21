package servicio;


import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class ConsolidationService {

    public List<String> consolidateWords(Path wordsDir) throws IOException {
        List<String> allWords = new ArrayList<>();

        try (var stream = Files.list(wordsDir)) {
            for (Path file : stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".words.txt"))
                    .sorted()
                    .toList()) {

                try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (!line.isBlank()) {
                            allWords.add(line.toLowerCase(Locale.ROOT));
                        }
                    }
                }
            }
        }

        Collections.sort(allWords);
        return allWords;
    }

    public void writeConsolidated(Path outputFile, List<String> words) throws IOException {
        Path parent = outputFile.getParent();
        if (parent != null) Files.createDirectories(parent);

        try (BufferedWriter writer = Files.newBufferedWriter(
                outputFile,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING)) {

            for (String word : words) {
                writer.write(word);
                writer.write("\r\n"); // CRLF
            }
        }
    }
}
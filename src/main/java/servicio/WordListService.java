package servicio;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.NavigableSet;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WordListService {

    // Letras (incluye acentos) + dígitos, con '-' o '\'' internos opcionales
    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}\\p{Nd}]+(?:[-'][\\p{L}\\p{Nd}]+)*");

    // Para no fallar si hay caracteres raros
    private static Reader safeReader(Path p) throws IOException {
        CharsetDecoder dec = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
        return new InputStreamReader(Files.newInputStream(p), dec);
    }

    /**
     * Extrae palabras, las normaliza a minúsculas y las ordena.
     * Devuelve un set ordenado (únicas).
     */
    public NavigableSet<String> extractSortedUniqueWords(Path inputTxt) throws IOException {
        NavigableSet<String> words = new TreeSet<>();

        try (BufferedReader br = new BufferedReader(safeReader(inputTxt))) {
            String line;
            while ((line = br.readLine()) != null) {
                Matcher m = WORD_PATTERN.matcher(line);
                while (m.find()) {
                    String w = m.group().toLowerCase(Locale.ROOT);
                    words.add(w);
                }
            }
        }

        return words;
    }

    /**
     * Escribe una palabra por línea, con CRLF explícito (\r\n).
     */
    public void writeWords(Path outputFile, NavigableSet<String> words) throws IOException {
        Path parent = outputFile.toAbsolutePath().normalize().getParent();
        if (parent != null) Files.createDirectories(parent);

        try (BufferedWriter w = Files.newBufferedWriter(
                outputFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

            for (String word : words) {
                w.write(word);
                w.write("\r\n"); // CRLF (char 13 + char 10)
            }
        }
    }
}

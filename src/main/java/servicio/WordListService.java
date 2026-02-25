package servicio;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WordListService {

    // Letras (incluye acentos) + dígitos, con '-' o '\'' internos opcionales
    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}]+(?:[-'][\\p{L}]+)*");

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
    public List<String> extractWords(Path inputTxt) throws IOException {

        List<String> words = new ArrayList<>();

        try (BufferedReader br = new BufferedReader(safeReader(inputTxt))) {
            String line;
            while ((line = br.readLine()) != null) {
                Matcher m = WORD_PATTERN.matcher(line);
                while (m.find()) {
                    String w = m.group().toLowerCase(Locale.ROOT);
                    words.add(w); // ahora sí guarda TODAS las ocurrencias
                }
            }
        }

        return words.stream()
                .sorted()
                .toList();
    }
    /**
     * Escribe una palabra por línea, con CRLF explícito (\r\n).
     */
    public void writeWords(Path output, List<String> words) throws IOException {

        Files.createDirectories(output.getParent());

        try (BufferedWriter bw = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            for (String word : words) {
                bw.write(word);
                bw.newLine();
            }
        }
    }
}

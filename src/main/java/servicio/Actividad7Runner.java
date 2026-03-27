package servicio;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Actividad7Runner {

    // Token: letras o dígitos, permite guiones y apóstrofes en medio
    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}\\p{Nd}]+(?:[-'][\\p{L}\\p{Nd}]+)*");

    public void run(Path plainDir, Path dataDir, String matricula) throws IOException {
        if (!Files.isDirectory(plainDir)) {
            throw new IllegalArgumentException("No existe el directorio plain: " + plainDir.toAbsolutePath());
        }

        // ✅ Para NO sobreescribir Actividad 6:
        Path outDir = dataDir.resolve("a7");
        Files.createDirectories(outDir);

        Path dictPath = outDir.resolve("diccionario_a7.txt"); // token;#doc;postingStart
        Path postingPath = outDir.resolve("posting_a7.txt");   // doc;freq
        Path logPath = outDir.resolve("a7_" + matricula + ".txt");

        // Orden de docs: numérico si inicia con dígitos, si no alfabético
        Comparator<String> docComparator = (a, b) -> {
            Integer na = leadingNumberOrNull(a);
            Integer nb = leadingNumberOrNull(b);
            if (na != null && nb != null) return Integer.compare(na, nb);
            return a.compareTo(b);
        };

        // token -> (doc -> freq)
        Map<String, Map<String, Integer>> index = new TreeMap<>(); // tokens ordenados

        long totalStart = System.nanoTime();

        List<Path> plainFiles = listPlainFiles(plainDir);
        if (plainFiles.isEmpty()) {
            throw new IllegalStateException("No encontré archivos .txt dentro de: " + plainDir.toAbsolutePath());
        }

        try (BufferedWriter logW = Files.newBufferedWriter(logPath, StandardCharsets.UTF_8)) {

            // 1) Procesar cada archivo + medir tiempo por archivo
            for (Path docPath : plainFiles) {
                long t0 = System.nanoTime();

                String docLabel = toDocLabel(docPath); // ej: 003.txt -> 003.html

                // Conteo por documento (token -> freq en este doc)
                Map<String, Integer> tfDoc = new HashMap<>();

                try (BufferedReader br = Files.newBufferedReader(docPath, StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        Matcher m = WORD_PATTERN.matcher(line);
                        while (m.find()) {
                            String token = m.group().toLowerCase(Locale.ROOT);
                            tfDoc.merge(token, 1, Integer::sum);
                        }
                    }
                }

                // Volcar al índice invertido
                for (Map.Entry<String, Integer> e : tfDoc.entrySet()) {
                    String token = e.getKey();
                    int freq = e.getValue();

                    index.computeIfAbsent(token, k -> new TreeMap<>(docComparator))
                            .put(docLabel, freq);
                }

                long t1 = System.nanoTime();
                double secs = (t1 - t0) / 1_000_000_000.0;

                logW.write(docPath.toAbsolutePath() + " " + String.format(Locale.US, "%.2f", secs));
                logW.newLine();
            }

            // 2) Generar diccionario + posting
            writeDictionaryAndPosting(index, dictPath, postingPath);

            long totalEnd = System.nanoTime();
            double totalSecs = (totalEnd - totalStart) / 1_000_000_000.0;

            logW.newLine();
            logW.write("Tiempo total de ejecucion del programa: " +
                    String.format(Locale.US, "%.2f", totalSecs) + " segundos");
            logW.newLine();
        }
    }

    /**
     * Diccionario: token;#doc;postingStart
     * Posting: doc;freq
     * postingStart se calcula por #registros (líneas) en posting, inicia en 0.
     */
    private void writeDictionaryAndPosting(
            Map<String, Map<String, Integer>> index,
            Path dictPath,
            Path postingPath
    ) throws IOException {

        int postingPos = 0; // posición por REGISTRO (línea) en posting

        try (BufferedWriter dictW = Files.newBufferedWriter(dictPath, StandardCharsets.UTF_8);
             BufferedWriter postW = Files.newBufferedWriter(postingPath, StandardCharsets.UTF_8)) {

            for (Map.Entry<String, Map<String, Integer>> tokenEntry : index.entrySet()) {
                String token = tokenEntry.getKey();
                Map<String, Integer> docsMap = tokenEntry.getValue();

                int docCount = docsMap.size();

                // Diccionario: token;#doc;postingStart
                dictW.write(token + ";" + docCount + ";" + postingPos);
                dictW.newLine();

                // Posting: doc;freq (una línea por doc)
                for (Map.Entry<String, Integer> docEntry : docsMap.entrySet()) {
                    postW.write(docEntry.getKey() + ";" + docEntry.getValue());
                    postW.newLine();
                }

                postingPos += docCount;
            }
        }
    }

    private List<Path> listPlainFiles(Path plainDir) throws IOException {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(plainDir, "*.txt")) {
            for (Path p : ds) {
                if (Files.isRegularFile(p)) files.add(p);
            }
        }
        files.sort(Comparator.comparing(p -> p.getFileName().toString()));
        return files;
    }

    // Si tu plain es "003.txt" → el posting pide "003.html"
    private String toDocLabel(Path docPath) {
        String name = docPath.getFileName().toString();
        if (name.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            return name.substring(0, name.length() - 4) + ".html";
        }
        return name;
    }

    // Extrae número inicial de "005.html" -> 5 (sirve para ordenar como el ejemplo)
    private Integer leadingNumberOrNull(String s) {
        int i = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        if (i == 0) return null;
        try {
            return Integer.parseInt(s.substring(0, i));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
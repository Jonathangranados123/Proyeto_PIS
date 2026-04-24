package servicio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Actividad11Runner {

    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}\\p{Nd}]+(?:[-'][\\p{L}\\p{Nd}]+)*");

    // Si quieres mantener continuidad con A9/A10:
    private static final int MIN_TOTAL_FREQ = 3;

    public void run(Path plainDir, Path dataDir, String matricula, Path stoplistPath) throws IOException {
        if (!Files.isDirectory(plainDir)) {
            throw new IllegalArgumentException("No existe el directorio plain: " + plainDir.toAbsolutePath());
        }

        // Salida A11 (no sobreescribe)
        Path outDir = dataDir.resolve("a11");
        Files.createDirectories(outDir);

        Path documentsPath = outDir.resolve("documents_a11.txt");
        Path dictPath = outDir.resolve("diccionario_a11.txt");
        Path postingPath = outDir.resolve("posting_a11.txt");
        Path logPath = outDir.resolve("a11_" + matricula + ".txt");

        // Stoplist opcional (si no existe, se ignora)
        Set<String> stopWords = new HashSet<>();
        boolean useStoplist = Files.exists(stoplistPath);
        if (useStoplist) stopWords = loadStopWords(stoplistPath);

        List<Path> plainFiles = listPlainFiles(plainDir);
        if (plainFiles.isEmpty()) {
            throw new IllegalStateException("No encontré archivos .txt en: " + plainDir.toAbsolutePath());
        }

        long totalStart = System.nanoTime();

        // 1) Crear IDs únicos para documentos (1..N) en orden de nombre de archivo
        // docID -> docName (.html) y docPath completo (opcional)
        Map<Integer, String> docNameById = new LinkedHashMap<>();
        Map<Path, Integer> docIdByPath = new HashMap<>();

        int docIdCounter = 1;
        for (Path p : plainFiles) {
            docIdByPath.put(p, docIdCounter);
            docNameById.put(docIdCounter, toHtmlName(p)); // ej: 003.txt -> 003.html
            docIdCounter++;
        }

        // Guardar documents file
        writeDocumentsFile(docNameById, documentsPath);

        // 2) Tokenizar por documento (stoplist + len1) y acumular globalFreq
        Map<Integer, Map<String, Integer>> tfByDoc = new HashMap<>(); // docID -> (token -> freq)
        Map<String, Integer> globalFreq = new HashMap<>();            // token -> total freq

        try (BufferedWriter logW = Files.newBufferedWriter(logPath, StandardCharsets.UTF_8)) {

            for (Path docPath : plainFiles) {
                long t0 = System.nanoTime();

                int docId = docIdByPath.get(docPath);

                Map<String, Integer> tfDoc = new HashMap<>();
                try (BufferedReader br = Files.newBufferedReader(docPath, StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        Matcher m = WORD_PATTERN.matcher(line);
                        while (m.find()) {
                            String token = m.group().toLowerCase(Locale.ROOT);

                            // eliminar longitud 1
                            if (token.length() == 1) continue;

                            // stoplist (si existe)
                            if (useStoplist && stopWords.contains(token)) continue;

                            tfDoc.merge(token, 1, Integer::sum);
                        }
                    }
                }

                tfByDoc.put(docId, tfDoc);
                for (Map.Entry<String, Integer> e : tfDoc.entrySet()) {
                    globalFreq.merge(e.getKey(), e.getValue(), Integer::sum);
                }

                long t1 = System.nanoTime();
                double secs = (t1 - t0) / 1_000_000_000.0;

                logW.write(docPath.toAbsolutePath() + " " + String.format(Locale.US, "%.2f", secs));
                logW.newLine();
            }

            // 3) Filtro low-frequency (como A9/A10)
            List<String> keptTokens = new ArrayList<>();
            for (Map.Entry<String, Integer> e : globalFreq.entrySet()) {
                if (e.getValue() >= MIN_TOTAL_FREQ) keptTokens.add(e.getKey());
            }
            keptTokens.sort(String::compareTo);

            // 4) Construir índice invertido: token -> (docID -> freq)
            // y totalTokens por doc (solo con tokens kept, para el denominador)
            Map<String, Map<Integer, Integer>> index = new TreeMap<>();
            Map<Integer, Integer> docTotalTokens = new HashMap<>();

            for (Map.Entry<Integer, Map<String, Integer>> docEntry : tfByDoc.entrySet()) {
                int docId = docEntry.getKey();
                Map<String, Integer> tfDoc = docEntry.getValue();

                int totalKept = 0;
                for (String token : keptTokens) {
                    Integer freq = tfDoc.get(token);
                    if (freq != null) {
                        index.computeIfAbsent(token, k -> new TreeMap<>()).put(docId, freq);
                        totalKept += freq;
                    }
                }
                docTotalTokens.put(docId, totalKept);
            }

            // 5) Generar diccionario + posting (posting usa docID + peso)
            // Diccionario: token;#doc;postingStart
            // Posting: docID + peso (peso = freq*100/totalTokensDoc)
            int postingPos = 0;

            try (BufferedWriter dictW = Files.newBufferedWriter(dictPath, StandardCharsets.UTF_8);
                 BufferedWriter postW = Files.newBufferedWriter(postingPath, StandardCharsets.UTF_8)) {

                for (String token : keptTokens) {
                    Map<Integer, Integer> postings = index.get(token);
                    if (postings == null || postings.isEmpty()) continue;

                    int docCount = postings.size();
                    int start = postingPos;

                    // Diccionario
                    dictW.write(token + ";" + docCount + ";" + start);
                    dictW.newLine();

                    // Posting (docID + peso) - formato fijo 10 chars (3 + 7) similar a ejemplo
                    for (Map.Entry<Integer, Integer> pe : postings.entrySet()) {
                        int docId = pe.getKey();
                        int freq = pe.getValue();
                        int denom = docTotalTokens.getOrDefault(docId, 0);

                        double weight = (denom == 0) ? 0.0 : (freq * 100.0) / denom;

                        // docID Char3 + peso Char7 (4 decimales) => 10 chars total
                        String docIdStr = padLeft(Integer.toString(docId), 3);
                        String wStr = formatFixedDouble(weight, 7, 4);
                        postW.write(docIdStr + wStr);
                        postW.newLine();
                    }

                    postingPos += docCount;
                }
            }

            // 6) Log resumen
            long totalEnd = System.nanoTime();
            double totalSecs = (totalEnd - totalStart) / 1_000_000_000.0;

            logW.newLine();
            logW.write("Documents: " + docNameById.size());
            logW.newLine();
            logW.write("Stoplist usada: " + useStoplist);
            logW.newLine();
            logW.write("MIN_TOTAL_FREQ: " + MIN_TOTAL_FREQ);
            logW.newLine();
            logW.write("Tokens (después de filtros): " + keptTokens.size());
            logW.newLine();
            logW.write("Tiempo total de ejecucion del programa: " +
                    String.format(Locale.US, "%.2f", totalSecs) + " segundos");
            logW.newLine();
        }
    }

    // ---------------- Documents file ----------------

    private void writeDocumentsFile(Map<Integer, String> docNameById, Path out) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            // Formato sencillo: docID;docName
            // (si quieres path completo, cambia docName por ruta completa)
            for (Map.Entry<Integer, String> e : docNameById.entrySet()) {
                w.write(e.getKey() + ";" + e.getValue());
                w.newLine();
            }
        }
    }

    // ---------------- Helpers ----------------

    private static Set<String> loadStopWords(Path stoplistPath) throws IOException {
        Set<String> set = new HashSet<>();
        try (BufferedReader br = Files.newBufferedReader(stoplistPath, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                String w = line.trim().toLowerCase(Locale.ROOT);
                if (!w.isEmpty()) set.add(w);
            }
        }
        return set;
    }

    private static List<Path> listPlainFiles(Path plainDir) throws IOException {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(plainDir, "*.txt")) {
            for (Path p : ds) if (Files.isRegularFile(p)) files.add(p);
        }
        files.sort(Comparator.comparing(p -> p.getFileName().toString()));
        return files;
    }

    private static String toHtmlName(Path plainTxt) {
        String name = plainTxt.getFileName().toString();
        if (name.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            return name.substring(0, name.length() - 4) + ".html";
        }
        return name;
    }

    private static String padLeft(String s, int w) {
        if (s == null) s = "";
        if (s.length() >= w) return s.substring(s.length() - w);
        StringBuilder sb = new StringBuilder(w);
        while (sb.length() + s.length() < w) sb.append(' ');
        sb.append(s);
        return sb.toString();
    }

    private static String formatFixedDouble(double val, int width, int decimals) {
        String fmt = "%" + width + "." + decimals + "f";
        String s = String.format(Locale.US, fmt, val);
        if (s.length() > width) return s.substring(s.length() - width);
        return s;
    }
}
package servicio;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Actividad10Runner {

    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}\\p{Nd}]+(?:[-'][\\p{L}\\p{Nd}]+)*");

    // Mantengo el mismo criterio de A9 para continuidad. Si no quieres este filtro, ponlo en 1.
    private static final int MIN_TOTAL_FREQ = 3;

    public void run(Path plainDir, Path dataDir, String matricula, Path stoplistPath) throws IOException {
        if (!Files.isDirectory(plainDir)) {
            throw new IllegalArgumentException("No existe el directorio plain: " + plainDir.toAbsolutePath());
        }
        if (!Files.exists(stoplistPath)) {
            throw new IllegalArgumentException("No existe el stoplist: " + stoplistPath.toAbsolutePath());
        }

        Path outDir = dataDir.resolve("a10"); // ✅ no sobreescribe
        Files.createDirectories(outDir);

        Path dictPath = outDir.resolve("diccionario_a10.txt");
        Path postingPath = outDir.resolve("posting_a10.txt");
        Path logPath = outDir.resolve("a10_" + matricula + ".txt");

        Set<String> stopWords = loadStopWords(stoplistPath);

        List<Path> plainFiles = listPlainFiles(plainDir);
        if (plainFiles.isEmpty()) {
            throw new IllegalStateException("No encontré archivos .txt en: " + plainDir.toAbsolutePath());
        }

        long totalStart = System.nanoTime();

        // token -> (docId -> freq)
        Map<String, Map<Integer, Integer>> index = new TreeMap<>();
        // token -> frecuencia global total
        Map<String, Integer> globalFreq = new HashMap<>();
        // docId -> totalTokens (después de TODOS los filtros finales)
        Map<Integer, Integer> docTotalTokens = new HashMap<>();

        // Para calcular docTotalTokens correctamente con el filtro de baja frecuencia:
        // 1) Primero juntamos tf por doc (sin lowfreq), globalFreq
        // 2) Decidimos tokens que se quedan (lowfreq)
        // 3) Calculamos docTotalTokens sumando solo tokens que se quedan

        // Guardamos temporalmente por doc: docId -> (token -> freq) (solo tokens ya filtrados por stoplist y len1)
        Map<Integer, Map<String, Integer>> tfByDoc = new HashMap<>();

        try (BufferedWriter logW = Files.newBufferedWriter(logPath, StandardCharsets.UTF_8)) {

            // ---- PASO 1: procesar cada archivo (tiempo por archivo) ----
            for (Path docPath : plainFiles) {
                long t0 = System.nanoTime();

                int docId = toDocId(docPath.getFileName().toString());

                Map<String, Integer> tfDoc = new HashMap<>();
                try (BufferedReader br = Files.newBufferedReader(docPath, StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        Matcher m = WORD_PATTERN.matcher(line);
                        while (m.find()) {
                            String token = m.group().toLowerCase(Locale.ROOT);

                            // Filtro: longitud 1
                            if (token.length() == 1) continue;

                            // Filtro: stoplist
                            if (stopWords.contains(token)) continue;

                            tfDoc.merge(token, 1, Integer::sum);
                        }
                    }
                }

                // Guardar y acumular global
                tfByDoc.put(docId, tfDoc);
                for (Map.Entry<String, Integer> e : tfDoc.entrySet()) {
                    globalFreq.merge(e.getKey(), e.getValue(), Integer::sum);
                }

                long t1 = System.nanoTime();
                double secs = (t1 - t0) / 1_000_000_000.0;
                logW.write(docPath.toAbsolutePath() + " " + String.format(Locale.US, "%.2f", secs));
                logW.newLine();
            }

            // ---- PASO 2: decidir tokens que se quedan (low frequency) ----
            // keptTokens en orden alfabético (TreeMap)
            List<String> keptTokens = new ArrayList<>();
            for (String token : globalFreq.keySet()) {
                if (globalFreq.getOrDefault(token, 0) >= MIN_TOTAL_FREQ) {
                    keptTokens.add(token);
                }
            }
            keptTokens.sort(String::compareTo);

            // ---- PASO 3: construir index SOLO con tokens kept + calcular docTotalTokens (denominador) ----
            for (Map.Entry<Integer, Map<String, Integer>> docEntry : tfByDoc.entrySet()) {
                int docId = docEntry.getKey();
                Map<String, Integer> tfDoc = docEntry.getValue();

                int totalKept = 0;
                for (String token : keptTokens) {
                    Integer freq = tfDoc.get(token);
                    if (freq != null) {
                        index.computeIfAbsent(token, k -> new TreeMap<>())
                                .put(docId, freq);
                        totalKept += freq;
                    }
                }
                docTotalTokens.put(docId, totalKept);
            }

            // ---- PASO 4: calcular máximos para tamaños de columnas ----
            int maxTokenLen = keptTokens.stream().mapToInt(String::length).max().orElse(1);
            int maxDocCount = index.values().stream().mapToInt(Map::size).max().orElse(0);

            // postingStart máximo: suma total de registros posting
            int totalPostingRecords = index.values().stream().mapToInt(Map::size).sum();
            int maxPostingStart = Math.max(0, totalPostingRecords - 1);

            int maxDocId = docTotalTokens.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);

            // maxWeight (necesario para ancho)
            double maxWeight = 0.0;
            for (Map.Entry<String, Map<Integer, Integer>> te : index.entrySet()) {
                for (Map.Entry<Integer, Integer> pe : te.getValue().entrySet()) {
                    int docId = pe.getKey();
                    int freq = pe.getValue();
                    int denom = docTotalTokens.getOrDefault(docId, 0);
                    if (denom > 0) {
                        double w = (freq * 100.0) / denom;
                        if (w > maxWeight) maxWeight = w;
                    }
                }
            }

            // ---- PASO 5: decidir tamaños (recordLen compatible con 80) ----
            // Diccionario: token + #doc + postingStart
            int docW = Math.max(3, digits(maxDocCount));
            int startW = Math.max(4, digits(maxPostingStart));
            int tokenWMin = Math.max(13, maxTokenLen);

            int dictRecLen = chooseRecordLen(tokenWMin + docW + startW);
            int tokenW = dictRecLen - docW - startW;

            // Posting: DocID + Peso (3 decimales)
            int docIdW = Math.max(3, digits(maxDocId));
            int weightWMin = Math.max(7, weightWidth(maxWeight, 3));
            int postRecLen = chooseRecordLen(docIdW + weightWMin);
            int weightW = postRecLen - docIdW;

            // ---- PASO 6: escribir diccionario + posting con pesos ----
            int postingPos = 0;

            // Diccionario (secuencial): token | #doc | postingStart (fixed width)
            try (BufferedWriter dictWri = Files.newBufferedWriter(dictPath, StandardCharsets.UTF_8)) {
                for (String token : keptTokens) {
                    Map<Integer, Integer> postings = index.get(token);
                    if (postings == null || postings.isEmpty()) continue;

                    int docCount = postings.size();
                    int start = postingPos;

                    dictWri.write(padRight(token, tokenW));
                    dictWri.write(padLeft(Integer.toString(docCount), docW));
                    dictWri.write(padLeft(Integer.toString(start), startW));
                    dictWri.write("\n"); // uso '\n' fijo
                    postingPos += docCount;
                }
            }

            // Posting: DocID | Peso (fixed width)
            try (BufferedWriter postWri = Files.newBufferedWriter(postingPath, StandardCharsets.UTF_8)) {
                for (String token : keptTokens) {
                    Map<Integer, Integer> postings = index.get(token);
                    if (postings == null) continue;

                    for (Map.Entry<Integer, Integer> pe : postings.entrySet()) {
                        int docId = pe.getKey();
                        int freq = pe.getValue();
                        int denom = docTotalTokens.getOrDefault(docId, 0);

                        // si denom=0 (muy raro), evita /0
                        double weight = (denom == 0) ? 0.0 : (freq * 100.0) / denom;

                        postWri.write(padLeft(Integer.toString(docId), docIdW));
                        postWri.write(formatFixedDouble(weight, weightW, 3));
                        postWri.write("\n");
                    }
                }
            }

            // ---- PASO 7: log resumen ----
            long totalEnd = System.nanoTime();
            double totalSecs = (totalEnd - totalStart) / 1_000_000_000.0;

            logW.newLine();
            logW.write("Stoplist: " + stoplistPath.toAbsolutePath());
            logW.newLine();
            logW.write("MIN_TOTAL_FREQ: " + MIN_TOTAL_FREQ);
            logW.newLine();
            logW.write("Tokens kept: " + keptTokens.size());
            logW.newLine();
            logW.write("Dict widths: token=" + tokenW + ", #doc=" + docW + ", start=" + startW + " (recLen=" + dictRecLen + ")");
            logW.newLine();
            logW.write("Posting widths: docId=" + docIdW + ", weight=" + weightW + " (recLen=" + postRecLen + ")");
            logW.newLine();
            logW.write("MaxWeight: " + String.format(Locale.US, "%.3f", maxWeight));
            logW.newLine();
            logW.write("Tiempo total de ejecucion del programa: " +
                    String.format(Locale.US, "%.2f", totalSecs) + " segundos");
            logW.newLine();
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

    // "003.txt" -> 3
    private static int toDocId(String filename) {
        int i = 0;
        while (i < filename.length() && Character.isDigit(filename.charAt(i))) i++;
        if (i == 0) return 0;
        try { return Integer.parseInt(filename.substring(0, i)); }
        catch (NumberFormatException ex) { return 0; }
    }

    private static int digits(int n) {
        n = Math.abs(n);
        if (n < 10) return 1;
        if (n < 100) return 2;
        if (n < 1000) return 3;
        if (n < 10000) return 4;
        if (n < 100000) return 5;
        if (n < 1000000) return 6;
        return Integer.toString(n).length();
    }

    // ancho mínimo para número con decimales fijos (ej: 480.500 => 7)
    private static int weightWidth(double maxVal, int decimals) {
        double v = Math.abs(maxVal);
        int intPart = (int) Math.floor(v);
        int intDigits = digits(intPart);
        return intDigits + 1 + decimals; // '.' + decimales
    }

    // Decide un recordLen “compatible con 80”.
    // Preferencia: divisor de 80 (10,16,20,40,80). Si no cabe, usa múltiplo de 80.
    private static int chooseRecordLen(int needed) {
        int[] divisors = {10, 16, 20, 40, 80};
        for (int d : divisors) {
            if (needed <= d && (80 % d == 0)) return d;
        }
        // si needed > 80, usa múltiplo de 80 (160,240,...)
        int mul = ((needed + 79) / 80) * 80;
        return mul;
    }

    private static String padRight(String s, int w) {
        if (s.length() >= w) return s.substring(0, w);
        StringBuilder sb = new StringBuilder(w);
        sb.append(s);
        while (sb.length() < w) sb.append(' ');
        return sb.toString();
    }

    private static String padLeft(String s, int w) {
        if (s.length() >= w) return s.substring(s.length() - w);
        StringBuilder sb = new StringBuilder(w);
        while (sb.length() + s.length() < w) sb.append(' ');
        sb.append(s);
        return sb.toString();
    }

    private static String formatFixedDouble(double val, int width, int decimals) {
        // width incluye todo el número (espacios + dígitos + punto)
        String fmt = "%"+width+"."+decimals+"f";
        String s = String.format(Locale.US, fmt, val);
        // si se desborda, recorta por la izquierda (último recurso)
        if (s.length() > width) return s.substring(s.length() - width);
        return s;
    }
}
package servicio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Actividad9Runner {

    // Igual que antes (incluye letras/dígitos, permite guion/apóstrofe en medio)
    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}\\p{Nd}]+(?:[-'][\\p{L}\\p{Nd}]+)*");

    // Criterio para “frecuencias bajas” (AJUSTA si quieres)
    // Se elimina el token si su frecuencia total global < MIN_TOTAL_FREQ
    private static final int MIN_TOTAL_FREQ = 3;

    // Para escoger tamaño de hash table
    private static final double LOAD_FACTOR = 0.70;

    public void run(Path plainDir, Path dataDir, String matricula, Path stoplistPath) throws IOException {
        if (!Files.isDirectory(plainDir)) {
            throw new IllegalArgumentException("No existe el directorio plain: " + plainDir.toAbsolutePath());
        }
        if (!Files.exists(stoplistPath)) {
            throw new IllegalArgumentException("No existe el stoplist: " + stoplistPath.toAbsolutePath());
        }

        // Salida A9 (no sobreescribe nada anterior)
        Path outDir = dataDir.resolve("a9");
        Files.createDirectories(outDir);

        Path dictHashPath = outDir.resolve("diccionario_hash_a9.txt");
        Path postingPath = outDir.resolve("posting_a9.txt");
        Path logPath = outDir.resolve("a9_" + matricula + ".txt");

        // 1) cargar stopwords
        Set<String> stopWords = loadStopWords(stoplistPath);

        // Orden de docs: numérico si inicia con dígitos, si no alfabético
        Comparator<String> docComparator = (a, b) -> {
            Integer na = leadingNumberOrNull(a);
            Integer nb = leadingNumberOrNull(b);
            if (na != null && nb != null) return Integer.compare(na, nb);
            return a.compareTo(b);
        };

        // token -> (doc -> freq)
        Map<String, Map<String, Integer>> index = new TreeMap<>();
        // frecuencia global total: token -> total
        Map<String, Integer> globalFreq = new HashMap<>();

        long totalStart = System.nanoTime();

        List<Path> plainFiles = listPlainFiles(plainDir);
        if (plainFiles.isEmpty()) {
            throw new IllegalStateException("No encontré archivos .txt en: " + plainDir.toAbsolutePath());
        }

        try (BufferedWriter logW = Files.newBufferedWriter(logPath, StandardCharsets.UTF_8)) {

            // 2) procesar archivos (medición por archivo)
            for (Path docPath : plainFiles) {
                long t0 = System.nanoTime();

                String docLabel = toDocLabel(docPath); // 003.txt -> 003.html

                Map<String, Integer> tfDoc = new HashMap<>();
                try (BufferedReader br = Files.newBufferedReader(docPath, StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        Matcher m = WORD_PATTERN.matcher(line);
                        while (m.find()) {
                            String token = m.group().toLowerCase(Locale.ROOT);

                            // Filtro 1: longitud 1 (letra o dígito)
                            if (token.length() == 1) continue;

                            // Filtro 2: stopwords
                            if (stopWords.contains(token)) continue;

                            tfDoc.merge(token, 1, Integer::sum);
                        }
                    }
                }

                // volcar doc -> index + globalFreq
                for (Map.Entry<String, Integer> e : tfDoc.entrySet()) {
                    String token = e.getKey();
                    int freq = e.getValue();

                    index.computeIfAbsent(token, k -> new TreeMap<>(docComparator))
                            .put(docLabel, freq);

                    globalFreq.merge(token, freq, Integer::sum);
                }

                long t1 = System.nanoTime();
                double secs = (t1 - t0) / 1_000_000_000.0;
                logW.write(docPath.toAbsolutePath() + " " + String.format(Locale.US, "%.2f", secs));
                logW.newLine();
            }

            // 3) filtro 3: frecuencias globales bajas
            // nos quedamos solo con tokens con total >= MIN_TOTAL_FREQ
            List<String> keptTokens = new ArrayList<>();
            for (String token : index.keySet()) {
                int total = globalFreq.getOrDefault(token, 0);
                if (total >= MIN_TOTAL_FREQ) keptTokens.add(token);
            }

            // 4) hash table con tokens filtrados
            int numTokensKept = keptTokens.size();
            int tableSize = nextPrime((int) Math.ceil(numTokensKept / LOAD_FACTOR));
            HashDictionary dict = new HashDictionary(tableSize);

            // 5) generar posting + llenar diccionario hash con postingStart correcto
            int postingPos = 0;
            try (BufferedWriter postW = Files.newBufferedWriter(postingPath, StandardCharsets.UTF_8)) {
                for (String token : keptTokens) {
                    Map<String, Integer> docsMap = index.get(token);
                    if (docsMap == null || docsMap.isEmpty()) continue;

                    int docCount = docsMap.size();
                    int postingStart = postingPos;

                    dict.put(token, docCount, postingStart);

                    for (Map.Entry<String, Integer> docEntry : docsMap.entrySet()) {
                        postW.write(docEntry.getKey() + ";" + docEntry.getValue());
                        postW.newLine();
                    }

                    postingPos += docCount;
                }
            }

            // 6) bajar hash a ASCII (con vacíos)
            writeHashDictionaryToFile(dict, dictHashPath);

            // 7) log resumen + total
            long totalEnd = System.nanoTime();
            double totalSecs = (totalEnd - totalStart) / 1_000_000_000.0;

            logW.newLine();
            logW.write("Stoplist: " + stoplistPath.toAbsolutePath());
            logW.newLine();
            logW.write("MIN_TOTAL_FREQ: " + MIN_TOTAL_FREQ);
            logW.newLine();
            logW.write("Tokens (después de filtros): " + numTokensKept);
            logW.newLine();
            logW.write("Tamaño hash table: " + tableSize);
            logW.newLine();
            logW.write("Colisiones: " + dict.getCollisions());
            logW.newLine();
            logW.write("Tiempo total de ejecucion del programa: " +
                    String.format(Locale.US, "%.2f", totalSecs) + " segundos");
            logW.newLine();
        }
    }

    // ----------------- Hash Table (Open Addressing: Linear Probing) -----------------

    static class HashDictionary {
        static class Entry {
            final String token;
            final int docCount;
            final int postingStart;
            Entry(String token, int docCount, int postingStart) {
                this.token = token;
                this.docCount = docCount;
                this.postingStart = postingStart;
            }
        }

        private final Entry[] table;
        private long collisions = 0;

        HashDictionary(int size) {
            this.table = new Entry[size];
        }

        long getCollisions() {
            return collisions;
        }

        int size() {
            return table.length;
        }

        Entry entryAt(int idx) {
            return table[idx];
        }

        void put(String token, int docCount, int postingStart) {
            int idx = hashIndex(token, table.length);

            while (table[idx] != null) {
                if (table[idx].token.equals(token)) return;
                collisions++;
                idx = (idx + 1) % table.length;
            }

            table[idx] = new Entry(token, docCount, postingStart);
        }

        private int hashIndex(String token, int mod) {
            int h = token.hashCode() & 0x7fffffff;
            return h % mod;
        }
    }

    private void writeHashDictionaryToFile(HashDictionary dict, Path out) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            for (int i = 0; i < dict.size(); i++) {
                HashDictionary.Entry e = dict.entryAt(i);
                if (e == null) {
                    // registro vacío (criterio)
                    w.write(";0;-1");
                } else {
                    w.write(e.token + ";" + e.docCount + ";" + e.postingStart);
                }
                w.newLine();
            }
        }
    }

    // ----------------- Stoplist + Helpers -----------------

    private Set<String> loadStopWords(Path stoplistPath) throws IOException {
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

    private List<Path> listPlainFiles(Path plainDir) throws IOException {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(plainDir, "*.txt")) {
            for (Path p : ds) if (Files.isRegularFile(p)) files.add(p);
        }
        files.sort(Comparator.comparing(p -> p.getFileName().toString()));
        return files;
    }

    private String toDocLabel(Path docPath) {
        String name = docPath.getFileName().toString();
        if (name.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            return name.substring(0, name.length() - 4) + ".html";
        }
        return name;
    }

    private Integer leadingNumberOrNull(String s) {
        int i = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        if (i == 0) return null;
        try { return Integer.parseInt(s.substring(0, i)); }
        catch (NumberFormatException ex) { return null; }
    }

    private int nextPrime(int n) {
        if (n <= 2) return 2;
        int p = (n % 2 == 0) ? n + 1 : n;
        while (!isPrime(p)) p += 2;
        return p;
    }

    private boolean isPrime(int x) {
        if (x < 2) return false;
        if (x % 2 == 0) return x == 2;
        for (int i = 3; i * i <= x; i += 2) {
            if (x % i == 0) return false;
        }
        return true;
    }
}
package servicio;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Actividad8Runner {

    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}\\p{Nd}]+(?:[-'][\\p{L}\\p{Nd}]+)*");

    // Recomendación típica (puedes justificarla en el reporte)
    private static final double LOAD_FACTOR = 0.70;

    public void run(Path plainDir, Path dataDir, String matricula) throws IOException {
        if (!Files.isDirectory(plainDir)) {
            throw new IllegalArgumentException("No existe el directorio plain: " + plainDir.toAbsolutePath());
        }

        // Salida A8 (no sobreescribe actividades anteriores)
        Path outDir = dataDir.resolve("a8");
        Files.createDirectories(outDir);

        Path dictHashPath = outDir.resolve("diccionario_hash_a8.txt");
        Path postingPath = outDir.resolve("posting_a8.txt");
        Path logPath = outDir.resolve("a8_" + matricula + ".txt");

        Comparator<String> docComparator = (a, b) -> {
            Integer na = leadingNumberOrNull(a);
            Integer nb = leadingNumberOrNull(b);
            if (na != null && nb != null) return Integer.compare(na, nb);
            return a.compareTo(b);
        };

        // 1) Construir índice invertido: token -> (doc -> freq)
        // Usamos TreeMap solo para poder escribir posting en orden estable (alfabético)
        Map<String, Map<String, Integer>> index = new TreeMap<>();

        long totalStart = System.nanoTime();

        List<Path> plainFiles = listPlainFiles(plainDir);
        if (plainFiles.isEmpty()) {
            throw new IllegalStateException("No encontré archivos .txt en: " + plainDir.toAbsolutePath());
        }

        long collisions;   // se calculará al insertar en hash
        int tableSize;     // tamaño “óptimo” elegido

        try (BufferedWriter logW = Files.newBufferedWriter(logPath, StandardCharsets.UTF_8)) {

            // Medición por archivo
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
                            tfDoc.merge(token, 1, Integer::sum);
                        }
                    }
                }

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

            // 2) Elegir tamaño “óptimo” de hash table
            int numTokens = index.size();
            tableSize = nextPrime((int) Math.ceil(numTokens / LOAD_FACTOR));

            // 3) Crear hash table e insertar registros del diccionario (token, #doc, postingStart)
            HashDictionary dict = new HashDictionary(tableSize);

            // 4) Generar posting en orden estable + insertar en hash con postingStart correcto
            int postingPos = 0;
            try (BufferedWriter postW = Files.newBufferedWriter(postingPath, StandardCharsets.UTF_8)) {
                for (Map.Entry<String, Map<String, Integer>> tokenEntry : index.entrySet()) {
                    String token = tokenEntry.getKey();
                    Map<String, Integer> docsMap = tokenEntry.getValue();

                    int docCount = docsMap.size();
                    int postingStart = postingPos;

                    // Insertar en hash table (aquí se cuentan colisiones)
                    dict.put(token, docCount, postingStart);

                    // Escribir bloque de posting: doc;freq
                    for (Map.Entry<String, Integer> docEntry : docsMap.entrySet()) {
                        postW.write(docEntry.getKey() + ";" + docEntry.getValue());
                        postW.newLine();
                    }

                    postingPos += docCount;
                }
            }

            collisions = dict.getCollisions();

            // 5) Bajar hash table a ASCII (con registros vacíos)
            // Registro vacío ejemplo: ;0;-1
            writeHashDictionaryToFile(dict, dictHashPath);

            // 6) Escribir resumen al log
            long totalEnd = System.nanoTime();
            double totalSecs = (totalEnd - totalStart) / 1_000_000_000.0;

            logW.newLine();
            logW.write("Tamaño hash table: " + tableSize);
            logW.newLine();
            logW.write("Tokens: " + numTokens);
            logW.newLine();
            logW.write("Load factor objetivo: " + LOAD_FACTOR);
            logW.newLine();
            logW.write("Colisiones: " + collisions);
            logW.newLine();
            logW.write("Tiempo total de ejecucion del programa: " +
                    String.format(Locale.US, "%.2f", totalSecs) + " segundos");
            logW.newLine();
        }
    }

    private void writeHashDictionaryToFile(HashDictionary dict, Path out) throws IOException {

        // 1) Decide anchos (puedes fijarlos o calcularlos)
        int tokenW = 20;   // columna Token (ajústala si quieres)
        int docW   = 4;    // columna #Doc
        int postW  = 8;    // columna Posting

        // Si quieres que el ancho del token sea automático (más “pro”):
        // int tokenW = Math.max(13, maxTokenLength(dict) + 2);

        try (BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            for (int i = 0; i < dict.size(); i++) {
                HashDictionary.Entry e = dict.entryAt(i);

                String token = (e == null) ? "" : e.token;
                String doc   = (e == null) ? "0" : Integer.toString(e.docCount);
                String post  = (e == null) ? "-1" : Integer.toString(e.postingStart);

                // Formato tipo tabla: token (izq) + #doc (der) + posting (der)
                w.write(padRight(token, tokenW));
                w.write(padLeft(doc, docW));
                w.write(padLeft(post, postW));
                w.newLine();
            }
        }
    }

    private String padRight(String s, int w) {
        if (s == null) s = "";
        if (s.length() >= w) return s.substring(0, w);
        StringBuilder sb = new StringBuilder(w);
        sb.append(s);
        while (sb.length() < w) sb.append(' ');
        return sb.toString();
    }

    private String padLeft(String s, int w) {
        if (s == null) s = "";
        if (s.length() >= w) return s.substring(s.length() - w);
        StringBuilder sb = new StringBuilder(w);
        while (sb.length() + s.length() < w) sb.append(' ');
        sb.append(s);
        return sb.toString();
    }

    // Opcional (si quieres ancho token automático):
    private int maxTokenLength(HashDictionary dict) {
        int max = 0;
        for (int i = 0; i < dict.size(); i++) {
            HashDictionary.Entry e = dict.entryAt(i);
            if (e != null && e.token != null) {
                max = Math.max(max, e.token.length());
            }
        }
        return max;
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

        int size() {
            return table.length;
        }

        long getCollisions() {
            return collisions;
        }

        Entry entryAt(int idx) {
            return table[idx];
        }

        void put(String token, int docCount, int postingStart) {
            int idx = hashIndex(token, table.length);

            // Linear probing
            while (table[idx] != null) {
                // Si el mismo token ya existiera (no debería), lo dejamos igual o lo actualizamos
                if (table[idx].token.equals(token)) {
                    // opcional: actualizar (pero en este proyecto no debería repetirse)
                    return;
                }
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

    // ----------------- Helpers -----------------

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

    // tamaño óptimo: primo cercano a N / loadFactor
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
package servicio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Actividad13Runner {

    // Tokenización (similar a tus actividades)
    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}\\p{Nd}]+(?:[-'][\\p{L}\\p{Nd}]+)*");

    // Para que "nostop" tenga muchos tokens, no filtramos por baja frecuencia
    private static final int MIN_TOTAL_FREQ = 1;

    // Formatos fijos para acceso aleatorio (como la figura)
    // Diccionario hash: token(13) + #doc(3) + start(4) = 20 chars + '\n'
    private static final int DICT_REC_CHARS = 20;
    private static final int DICT_REC_BYTES = 21;

    // Posting: docId(3) + weight(7) = 10 chars + '\n'
    private static final int POST_REC_CHARS = 10;
    private static final int POST_REC_BYTES = 11;

    // Documents: docId(3) + space(1) + name(12) = 16 chars + '\n'
    private static final int DOC_REC_CHARS = 16;
    private static final int DOC_REC_BYTES = 17;

    // Archivos dentro de cada versión
    private static final String DICT_HASH_FILE = "diccionario_hash.txt";
    private static final String POST_FILE = "posting.txt";
    private static final String DOCS_FILE = "documents.txt";

    // ---------------- API principal ----------------

    /** Genera índices stop y nostop en data/a13/ si no existen */
    public void ensureIndexes(Path plainDir, Path dataDir, Path stoplistPath) throws IOException {
        Path base = dataDir.resolve("a13");
        Path stopDir = base.resolve("stop");
        Path noStopDir = base.resolve("nostop");
        Files.createDirectories(stopDir);
        Files.createDirectories(noStopDir);

        if (!hasIndexFiles(stopDir)) buildIndex(plainDir, stopDir, stoplistPath, true);
        if (!hasIndexFiles(noStopDir)) buildIndex(plainDir, noStopDir, stoplistPath, false);
    }

    /** Ejecuta una consulta (varios tokens) con búsqueda optimizada y devuelve Top 10 */
    public List<String> queryOptimizada(Path dataDir, String queryLine) throws IOException {
        List<String> tokens = splitAndNormalizeQuery(queryLine);
        if (tokens.isEmpty()) return List.of("Consulta vacía.");

        Path base = dataDir.resolve("a13");
        Path stopDir = base.resolve("stop");
        Path noStopDir = base.resolve("nostop");

        List<String> out = new ArrayList<>();
        out.add("Query: " + String.join(" ", tokens));
        out.add("");

        out.add("=== TOP 10 (CON stoplist) ===");
        out.addAll(queryOneIndexOptimized(stopDir, tokens));
        out.add("");

        out.add("=== TOP 10 (SIN stoplist) ===");
        out.addAll(queryOneIndexOptimized(noStopDir, tokens));

        return out;
    }

    // ---------------- BUILD (crear archivos) ----------------

    private void buildIndex(Path plainDir, Path outDir, Path stoplistPath, boolean useStoplist) throws IOException {
        if (!Files.isDirectory(plainDir)) {
            throw new IllegalArgumentException("No existe el directorio plain: " + plainDir.toAbsolutePath());
        }

        Set<String> stopWords = new HashSet<>();
        if (useStoplist) {
            if (!Files.exists(stoplistPath)) {
                throw new IllegalArgumentException("No existe stoplist: " + stoplistPath.toAbsolutePath());
            }
            stopWords = loadStopWords(stoplistPath);
        }

        List<Path> docs = listPlainFiles(plainDir);
        if (docs.isEmpty()) {
            throw new IllegalStateException("No hay .txt en: " + plainDir.toAbsolutePath());
        }

        Path dictPath = outDir.resolve(DICT_HASH_FILE);
        Path postPath = outDir.resolve(POST_FILE);
        Path docsPath = outDir.resolve(DOCS_FILE);

        // 1) docID (1..N) y documents.txt (tamaño fijo)
        Map<Path, Integer> docIdByPath = new HashMap<>();
        int id = 1;
        for (Path p : docs) {
            docIdByPath.put(p, id);
            id++;
        }
        writeDocumentsFixed(docs, docIdByPath, docsPath);

        // 2) tokenizar por doc y globalFreq (en memoria: build puede usar memoria)
        Map<Integer, Map<String, Integer>> tfByDoc = new HashMap<>();
        Map<String, Integer> globalFreq = new HashMap<>();

        for (Path p : docs) {
            int docId = docIdByPath.get(p);
            Map<String, Integer> tfDoc = new HashMap<>();

            try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                String line;
                while ((line = br.readLine()) != null) {
                    Matcher m = WORD_PATTERN.matcher(line);
                    while (m.find()) {
                        String token = normalizeToken(m.group());

                        if (token.isEmpty()) continue;
                        if (token.length() == 1) continue;
                        if (useStoplist && stopWords.contains(token)) continue;

                        tfDoc.merge(token, 1, Integer::sum);
                    }
                }
            }

            tfByDoc.put(docId, tfDoc);
            for (Map.Entry<String, Integer> e : tfDoc.entrySet()) {
                globalFreq.merge(e.getKey(), e.getValue(), Integer::sum);
            }
        }

        // 3) lowfreq (aquí MIN_TOTAL_FREQ=1 por default)
        List<String> keptTokens = new ArrayList<>();
        for (Map.Entry<String, Integer> e : globalFreq.entrySet()) {
            if (e.getValue() >= MIN_TOTAL_FREQ) keptTokens.add(e.getKey());
        }
        keptTokens.sort(String::compareTo);

        // 4) índice invertido token -> (docId -> freq) + totalTokens por doc
        Map<String, Map<Integer, Integer>> index = new TreeMap<>();
        Map<Integer, Integer> docTotalTokens = new HashMap<>();

        for (Map.Entry<Integer, Map<String, Integer>> de : tfByDoc.entrySet()) {
            int docId = de.getKey();
            Map<String, Integer> tfDoc = de.getValue();

            int total = 0;
            for (Map.Entry<String, Integer> e : tfDoc.entrySet()) {
                String token = e.getKey();
                int freq = e.getValue();
                if (!globalFreq.containsKey(token)) continue;
                if (globalFreq.get(token) < MIN_TOTAL_FREQ) continue;

                index.computeIfAbsent(token, k -> new TreeMap<>()).put(docId, freq);
                total += freq;
            }
            docTotalTokens.put(docId, total);
        }

        // 5) Crear posting secuencial y calcular start por token
        Map<String, DictValue> dictValues = new HashMap<>(); // token -> (#doc,start)
        int postingPos = 0;

        try (BufferedWriter postW = Files.newBufferedWriter(postPath, StandardCharsets.UTF_8)) {
            for (String token : keptTokens) {
                Map<Integer, Integer> postings = index.get(token);
                if (postings == null || postings.isEmpty()) continue;

                int docCount = postings.size();
                int start = postingPos;

                dictValues.put(token, new DictValue(docCount, start));

                for (Map.Entry<Integer, Integer> pe : postings.entrySet()) {
                    int docId = pe.getKey();
                    int freq = pe.getValue();
                    int denom = docTotalTokens.getOrDefault(docId, 0);
                    double weight = (denom == 0) ? 0.0 : (freq * 100.0) / denom;

                    // registro fijo 10 chars
                    postW.write(padLeft(Integer.toString(docId), 3));
                    postW.write(formatFixedDouble(weight, 7, 4));
                    postW.write("\n");
                }

                postingPos += docCount;
            }
        }

        // 6) Crear diccionario hash table (en memoria) y bajarlo a archivo fijo (20 chars)
        int tokensCount = dictValues.size();
        int tableSize = nextPrime((int) Math.ceil(tokensCount / 0.70));

        DictSlot[] table = new DictSlot[tableSize];
        long collisions = 0;

        for (Map.Entry<String, DictValue> e : dictValues.entrySet()) {
            String token = e.getKey();
            DictValue v = e.getValue();

            int idx0 = hash19(token, tableSize);
            int idx = idx0;

            while (table[idx] != null) {
                collisions++;
                idx = (idx + 1) % tableSize;
                if (idx == idx0) break;
            }
            table[idx] = new DictSlot(token, v.docCount, v.start);
        }

        // Dump fijo por slot (para búsqueda optimizada)
        try (BufferedWriter dictW = Files.newBufferedWriter(dictPath, StandardCharsets.UTF_8)) {
            for (int iSlot = 0; iSlot < tableSize; iSlot++) {
                DictSlot s = table[iSlot];

                String token = (s == null) ? "" : s.token;
                String docC = (s == null) ? "0" : Integer.toString(s.docCount);
                String start = (s == null) ? "-1" : Integer.toString(s.start);

                // token(13) + doc(3) + start(4) = 20
                dictW.write(padRight(token, 13));
                dictW.write(padLeft(docC, 3));
                dictW.write(padLeft(start, 4));
                dictW.write("\n");
            }
        }

        // (opcional) podrías registrar collisions en un log si lo necesitas
        // pero la consigna aquí pidió archivo de resultados, no log.
    }

    // ---------------- QUERY OPTIMIZADA (sin cargar archivos completos) ----------------

    private List<String> queryOneIndexOptimized(Path indexDir, List<String> tokens) throws IOException {
        Path dictPath = indexDir.resolve(DICT_HASH_FILE);
        Path postPath = indexDir.resolve(POST_FILE);
        Path docsPath = indexDir.resolve(DOCS_FILE);

        if (!Files.exists(dictPath) || !Files.exists(postPath) || !Files.exists(docsPath)) {
            return List.of("No existe índice en: " + indexDir.toAbsolutePath());
        }

        int tableSize = (int) (Files.size(dictPath) / DICT_REC_BYTES);

        // docId -> score (se acumula por token)
        Map<Integer, Double> scores = new HashMap<>();

        for (String token : tokens) {
            DictValue dv = findTokenInHashFile(dictPath, tableSize, token);
            if (dv == null || dv.docCount <= 0 || dv.start < 0) continue;

            // leer N registros del posting desde start (RandomAccessFile)
            try (RandomAccessFile raf = new RandomAccessFile(postPath.toFile(), "r")) {
                for (int i = 0; i < dv.docCount; i++) {
                    long offset = (long) (dv.start + i) * POST_REC_BYTES;
                    if (offset >= raf.length()) break;

                    raf.seek(offset);
                    byte[] buf = new byte[POST_REC_CHARS];
                    int read = raf.read(buf);
                    if (read < 3) break;

                    String rec = new String(buf, 0, read, StandardCharsets.UTF_8);
                    int docId = Integer.parseInt(rec.substring(0, 3).trim());
                    double w = Double.parseDouble(rec.substring(3).trim());

                    scores.merge(docId, w, Double::sum);
                }
            }
        }

        if (scores.isEmpty()) return List.of("0 resultados");

        // Top 10 por score desc
        PriorityQueue<DocScore> pq = new PriorityQueue<>(
                Comparator.comparingDouble((DocScore d) -> d.score).thenComparingInt(d -> d.docId)
        );

        for (Map.Entry<Integer, Double> e : scores.entrySet()) {
            DocScore ds = new DocScore(e.getKey(), e.getValue());
            if (pq.size() < 10) pq.add(ds);
            else if (ds.score > pq.peek().score) {
                pq.poll();
                pq.add(ds);
            }
        }

        List<DocScore> top = new ArrayList<>(pq);
        top.sort((a, b) -> {
            int c = Double.compare(b.score, a.score);
            if (c != 0) return c;
            return Integer.compare(a.docId, b.docId);
        });

        // Convertir docId -> nombre leyendo documents por acceso aleatorio (sin cargar todo)
        List<String> out = new ArrayList<>();
        out.add("Top documents:");

        try (RandomAccessFile rafDocs = new RandomAccessFile(docsPath.toFile(), "r")) {
            for (int i = 0; i < top.size(); i++) {
                DocScore ds = top.get(i);
                String name = readDocNameById(rafDocs, ds.docId);
                out.add((i + 1) + ". " + name + "  (score=" + String.format(Locale.US, "%.4f", ds.score) + ")");
            }
        }

        return out;
    }

    private DictValue findTokenInHashFile(Path dictPath, int tableSize, String token) throws IOException {
        int idx0 = hash19(token, tableSize);
        int idx = idx0;

        try (RandomAccessFile raf = new RandomAccessFile(dictPath.toFile(), "r")) {
            while (true) {
                long offset = (long) idx * DICT_REC_BYTES;
                if (offset >= raf.length()) return null;

                raf.seek(offset);
                byte[] buf = new byte[DICT_REC_CHARS];
                int read = raf.read(buf);
                if (read <= 0) return null;

                String rec = new String(buf, 0, read, StandardCharsets.UTF_8);

                String recToken = rec.substring(0, 13).trim();
                int docCount = Integer.parseInt(rec.substring(13, 16).trim());
                int start = Integer.parseInt(rec.substring(16).trim());

                // slot vacío => no encontrado
                if (recToken.isEmpty() && docCount == 0 && start == -1) return null;

                if (recToken.equals(token)) return new DictValue(docCount, start);

                // probing
                idx = (idx + 1) % tableSize;
                if (idx == idx0) return null;
            }
        }
    }

    private String readDocNameById(RandomAccessFile raf, int docId) throws IOException {
        // docId es 1..N; registro (docId-1)
        long offset = (long) (docId - 1) * DOC_REC_BYTES;
        if (offset < 0 || offset >= raf.length()) return "docId=" + docId;

        raf.seek(offset);
        byte[] buf = new byte[DOC_REC_CHARS];
        int read = raf.read(buf);
        if (read <= 0) return "docId=" + docId;

        String rec = new String(buf, 0, read, StandardCharsets.UTF_8);
        // "ddd name......"
        if (rec.length() < 4) return "docId=" + docId;
        return rec.substring(4).trim(); // nombre
    }

    // ---------------- documents.txt fixed ----------------

    private void writeDocumentsFixed(List<Path> docs, Map<Path, Integer> docIdByPath, Path docsPath) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(docsPath, StandardCharsets.UTF_8)) {
            for (Path p : docs) {
                int id = docIdByPath.get(p);
                String name = toHtmlName(p); // 003.txt -> 003.html

                w.write(padLeft(Integer.toString(id), 3));
                w.write(" ");                 // 1 char
                w.write(padRight(name, 12));  // 12 chars
                w.write("\n");                // total 16 + \n
            }
        }
    }

    // ---------------- token normalization ----------------

    /**
     * Normaliza para que:
     * - minúsculas
     * - sin acentos (para mantener tamaños fijos y hash consistente)
     * - conserva [a-z0-9-']
     */
    private static String normalizeToken(String raw) {
        if (raw == null) return "";
        String s = raw.toLowerCase(Locale.ROOT);

        // quitar diacríticos (á -> a)
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");

        // filtrar caracteres no deseados
        s = s.replaceAll("[^a-z0-9\\-']", "");
        return s.trim();
    }

    private static List<String> splitAndNormalizeQuery(String line) {
        if (line == null) return List.of();
        String[] parts = line.trim().split("\\s+");
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String p : parts) {
            String t = normalizeToken(p);
            if (!t.isEmpty()) out.add(t);
        }
        return new ArrayList<>(out);
    }

    // ---------------- hash function (sum*19 + char) ----------------

    private static int hash19(String token, int mod) {
        long sum = 0;
        for (int i = 0; i < token.length(); i++) {
            sum = (sum * 19) + token.charAt(i);
        }
        long idx = sum % mod;
        if (idx < 0) idx += mod;
        return (int) idx;
    }

    // ---------------- padding / formatting ----------------

    private static String padRight(String s, int w) {
        if (s == null) s = "";
        if (s.length() >= w) return s.substring(0, w);
        StringBuilder sb = new StringBuilder(w);
        sb.append(s);
        while (sb.length() < w) sb.append(' ');
        return sb.toString();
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

    // ---------------- stoplist / files ----------------

    private static Set<String> loadStopWords(Path stoplistPath) throws IOException {
        Set<String> set = new HashSet<>();
        try (BufferedReader br = Files.newBufferedReader(stoplistPath, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                String w = normalizeToken(line);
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

    private static boolean hasIndexFiles(Path dir) {
        return Files.isDirectory(dir)
                && Files.exists(dir.resolve(DICT_HASH_FILE))
                && Files.exists(dir.resolve(POST_FILE))
                && Files.exists(dir.resolve(DOCS_FILE));
    }

    // ---------------- small internal classes ----------------

    private static class DictValue {
        final int docCount;
        final int start;
        DictValue(int docCount, int start) { this.docCount = docCount; this.start = start; }
    }

    private static class DictSlot {
        final String token;
        final int docCount;
        final int start;
        DictSlot(String token, int docCount, int start) {
            this.token = token; this.docCount = docCount; this.start = start;
        }
    }

    private static class DocScore {
        final int docId;
        final double score;
        DocScore(int docId, double score) { this.docId = docId; this.score = score; }
    }

    // ---------------- prime helpers ----------------

    private static int nextPrime(int n) {
        if (n <= 2) return 2;
        int p = (n % 2 == 0) ? n + 1 : n;
        while (!isPrime(p)) p += 2;
        return p;
    }

    private static boolean isPrime(int x) {
        if (x < 2) return false;
        if (x % 2 == 0) return x == 2;
        for (int i = 3; i * i <= x; i += 2) if (x % i == 0) return false;
        return true;
    }
}
package servicio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Actividad12Runner {

    private static final Pattern WORD_PATTERN =
            Pattern.compile("[\\p{L}\\p{Nd}]+(?:[-'][\\p{L}\\p{Nd}]+)*");

    // Para que el índice SIN stoplist tenga "más tokens", dejamos lowfreq en 1 (no elimina por baja frecuencia).
    private static final int MIN_TOTAL_FREQ = 1;

    // Archivos dentro de cada versión (stop / nostop)
    private static final String DICT_FILE = "diccionario.txt";   // token;#doc;start
    private static final String POST_FILE = "posting.txt";       // 10 chars: docId(3)+weight(7) + '\n'
    private static final String DOCS_FILE = "documents.txt";     // docId;docName;fullPath
    private static final String LOG_FILE  = "a12_build_log.txt";

    private static final int POST_RECORD_CHARS = 10; // docId(3) + weight(7)
    private static final int POST_RECORD_BYTES = 11; // 10 chars + '\n'

    // --------- API principal ---------

    /** Construye (si faltan) los 2 juegos: data/a12/stop y data/a12/nostop */
    public void ensureBothIndexes(Path plainDir, Path dataDir, Path stoplistPath) throws IOException {
        Path base = dataDir.resolve("a12");
        Path stopDir = base.resolve("stop");
        Path noStopDir = base.resolve("nostop");

        Files.createDirectories(stopDir);
        Files.createDirectories(noStopDir);

        if (!hasIndexFiles(stopDir)) buildIndex(plainDir, stopDir, stoplistPath, true);
        if (!hasIndexFiles(noStopDir)) buildIndex(plainDir, noStopDir, stoplistPath, false);
    }

    /**
     * Busca una palabra en ambas versiones (stop y nostop) y devuelve las líneas ya formateadas para imprimir.
     * Asume que los índices ya existen (ensureBothIndexes).
     */
    public List<String> retrieveBoth(Path dataDir, String rawWord) throws IOException {
        String word = normalize(rawWord);
        if (word.isEmpty()) return List.of("Palabra vacía.");

        Path base = dataDir.resolve("a12");
        Path stopDir = base.resolve("stop");
        Path noStopDir = base.resolve("nostop");

        SearchIndex stopIndex = loadIndex(stopDir);
        SearchIndex noStopIndex = loadIndex(noStopDir);

        List<String> out = new ArrayList<>();
        out.add("Palabra: " + word);
        out.add("");

        out.add("=== Resultados CON stoplist ===");
        out.addAll(searchInIndex(stopIndex, word));
        out.add("");

        out.add("=== Resultados SIN stoplist ===");
        out.addAll(searchInIndex(noStopIndex, word));
        out.add("");

        return out;
    }

    // --------- BUILD (crear diccionario/posting/documents) ---------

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

        Path dictPath = outDir.resolve(DICT_FILE);
        Path postPath = outDir.resolve(POST_FILE);
        Path docsPath = outDir.resolve(DOCS_FILE);
        Path logPath  = outDir.resolve(LOG_FILE);

        long totalStart = System.nanoTime();

        // 1) docID (1..N) + documents file
        Map<Path, Integer> docIdByPath = new HashMap<>();
        Map<Integer, DocInfo> docInfoById = new LinkedHashMap<>();
        int id = 1;
        for (Path p : docs) {
            docIdByPath.put(p, id);

            String docName = toHtmlName(p);           // 003.txt -> 003.html
            String fullPath = docName;                // si quieres path completo, cambia aquí a p.toAbsolutePath()

            docInfoById.put(id, new DocInfo(id, docName, fullPath));
            id++;
        }
        writeDocumentsFile(docInfoById, docsPath);

        // 2) TF por doc y globalFreq
        Map<Integer, Map<String, Integer>> tfByDoc = new HashMap<>();
        Map<String, Integer> globalFreq = new HashMap<>();

        try (BufferedWriter logW = Files.newBufferedWriter(logPath, StandardCharsets.UTF_8)) {

            for (Path p : docs) {
                long t0 = System.nanoTime();

                int docId = docIdByPath.get(p);
                Map<String, Integer> tfDoc = new HashMap<>();

                try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        Matcher m = WORD_PATTERN.matcher(line);
                        while (m.find()) {
                            String token = m.group().toLowerCase(Locale.ROOT);

                            // eliminar tokens de 1 caracter
                            if (token.length() == 1) continue;

                            // stoplist solo si aplica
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
                logW.write(p.toAbsolutePath() + " " + String.format(Locale.US, "%.2f", secs));
                logW.newLine();
            }

            // 3) Tokens finales (lowfreq)
            Set<String> kept = new HashSet<>();
            for (Map.Entry<String, Integer> e : globalFreq.entrySet()) {
                if (e.getValue() >= MIN_TOTAL_FREQ) kept.add(e.getKey());
            }

            // 4) índice invertido token -> (docId -> freq) y totalTokensDoc
            Map<String, Map<Integer, Integer>> index = new TreeMap<>();
            Map<Integer, Integer> docTotalTokens = new HashMap<>();

            for (Map.Entry<Integer, Map<String, Integer>> de : tfByDoc.entrySet()) {
                int docId = de.getKey();
                Map<String, Integer> tfDoc = de.getValue();

                int total = 0;
                for (Map.Entry<String, Integer> e : tfDoc.entrySet()) {
                    String token = e.getKey();
                    int freq = e.getValue();
                    if (!kept.contains(token)) continue;

                    index.computeIfAbsent(token, k -> new TreeMap<>()).put(docId, freq);
                    total += freq;
                }
                docTotalTokens.put(docId, total);
            }

            // 5) escribir diccionario + posting (docID + peso)
            int postingPos = 0;

            try (BufferedWriter dictW = Files.newBufferedWriter(dictPath, StandardCharsets.UTF_8);
                 BufferedWriter postW = Files.newBufferedWriter(postPath, StandardCharsets.UTF_8)) {

                for (Map.Entry<String, Map<Integer, Integer>> te : index.entrySet()) {
                    String token = te.getKey();
                    Map<Integer, Integer> postings = te.getValue();
                    if (postings.isEmpty()) continue;

                    int docCount = postings.size();
                    int start = postingPos;

                    // diccionario: token;#doc;start
                    dictW.write(token + ";" + docCount + ";" + start);
                    dictW.newLine();

                    // posting: 10 chars por línea (docId 3 chars + weight 7 chars con 4 decimales)
                    for (Map.Entry<Integer, Integer> pe : postings.entrySet()) {
                        int docId = pe.getKey();
                        int freq = pe.getValue();
                        int denom = docTotalTokens.getOrDefault(docId, 0);
                        double weight = (denom == 0) ? 0.0 : (freq * 100.0) / denom;

                        String docIdStr = padLeft(Integer.toString(docId), 3);
                        String wStr = formatFixedDouble(weight, 7, 4);
                        postW.write(docIdStr + wStr);
                        postW.write("\n");
                    }

                    postingPos += docCount;
                }
            }

            long totalEnd = System.nanoTime();
            double totalSecs = (totalEnd - totalStart) / 1_000_000_000.0;

            logW.newLine();
            logW.write("useStoplist: " + useStoplist);
            logW.newLine();
            logW.write("MIN_TOTAL_FREQ: " + MIN_TOTAL_FREQ);
            logW.newLine();
            logW.write("Docs: " + docInfoById.size());
            logW.newLine();
            logW.write("Tokens: " + index.size());
            logW.newLine();
            logW.write("Tiempo total: " + String.format(Locale.US, "%.2f", totalSecs) + " segundos");
            logW.newLine();
        }
    }

    // --------- RETRIEVE internals ---------

    private List<String> searchInIndex(SearchIndex idx, String word) throws IOException {
        DictEntry entry = idx.dict.get(word);
        if (entry == null) return List.of("0 resultados");

        List<Integer> docIds = readPostingDocIds(idx.postingPath, entry.start, entry.docCount);

        if (docIds.isEmpty()) return List.of("0 resultados");

        List<String> out = new ArrayList<>();
        for (int i = 0; i < docIds.size(); i++) {
            int docId = docIds.get(i);
            DocInfo di = idx.docs.get(docId);
            String name = (di == null) ? ("docId=" + docId) : di.name;
            out.add((i + 1) + ". " + name);
        }
        return out;
    }

    /**
     * Lee docIDs del posting usando acceso aleatorio (rápido):
     * offset = (start + i) * 11 bytes (10 chars + '\n')
     */
    private List<Integer> readPostingDocIds(Path postingPath, int start, int docCount) throws IOException {
        List<Integer> out = new ArrayList<>(docCount);

        try (RandomAccessFile raf = new RandomAccessFile(postingPath.toFile(), "r")) {
            for (int i = 0; i < docCount; i++) {
                long offset = (long) (start + i) * POST_RECORD_BYTES;
                if (offset >= raf.length()) break;

                raf.seek(offset);
                byte[] buf = new byte[POST_RECORD_CHARS];
                int read = raf.read(buf);
                if (read < 3) break;

                String rec = new String(buf, 0, read, StandardCharsets.UTF_8);
                String docStr = rec.substring(0, Math.min(3, rec.length())).trim();
                if (!docStr.isEmpty()) out.add(Integer.parseInt(docStr));
            }
        }

        return out;
    }

    // --------- Load index into memory ---------

    private SearchIndex loadIndex(Path dir) throws IOException {
        if (!hasIndexFiles(dir)) {
            throw new IllegalStateException("Faltan archivos de índice en: " + dir.toAbsolutePath());
        }
        Path dictPath = dir.resolve(DICT_FILE);
        Path postPath = dir.resolve(POST_FILE);
        Path docsPath = dir.resolve(DOCS_FILE);

        Map<String, DictEntry> dict = loadDictionary(dictPath);
        Map<Integer, DocInfo> docs = loadDocuments(docsPath);

        return new SearchIndex(dict, docs, postPath);
    }

    private Map<String, DictEntry> loadDictionary(Path dictPath) throws IOException {
        Map<String, DictEntry> map = new HashMap<>();
        try (BufferedReader br = Files.newBufferedReader(dictPath, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                String[] parts = line.split(";", -1);
                if (parts.length < 3) continue;

                String token = parts[0].trim().toLowerCase(Locale.ROOT);
                int docCount = Integer.parseInt(parts[1].trim());
                int start = Integer.parseInt(parts[2].trim());
                map.put(token, new DictEntry(docCount, start));
            }
        }
        return map;
    }

    private Map<Integer, DocInfo> loadDocuments(Path docsPath) throws IOException {
        Map<Integer, DocInfo> map = new HashMap<>();
        try (BufferedReader br = Files.newBufferedReader(docsPath, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                String[] parts = line.split(";", 3);
                if (parts.length < 2) continue;

                int id = Integer.parseInt(parts[0].trim());
                String name = parts[1].trim();
                String full = (parts.length >= 3) ? parts[2].trim() : name;
                map.put(id, new DocInfo(id, name, full));
            }
        }
        return map;
    }

    private void writeDocumentsFile(Map<Integer, DocInfo> docs, Path out) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            for (DocInfo d : docs.values()) {
                w.write(d.id + ";" + d.name + ";" + d.fullPath);
                w.newLine();
            }
        }
    }

    // --------- small structs ---------

    private static class SearchIndex {
        final Map<String, DictEntry> dict;
        final Map<Integer, DocInfo> docs;
        final Path postingPath;
        SearchIndex(Map<String, DictEntry> dict, Map<Integer, DocInfo> docs, Path postingPath) {
            this.dict = dict;
            this.docs = docs;
            this.postingPath = postingPath;
        }
    }

    private static class DictEntry {
        final int docCount;
        final int start;
        DictEntry(int docCount, int start) { this.docCount = docCount; this.start = start; }
    }

    private static class DocInfo {
        final int id;
        final String name;
        final String fullPath;
        DocInfo(int id, String name, String fullPath) { this.id = id; this.name = name; this.fullPath = fullPath; }
    }

    // --------- helpers ---------

    private static String normalize(String s) {
        return (s == null) ? "" : s.toLowerCase(Locale.ROOT).trim();
    }

    private static boolean hasIndexFiles(Path dir) {
        return Files.isDirectory(dir)
                && Files.exists(dir.resolve(DICT_FILE))
                && Files.exists(dir.resolve(POST_FILE))
                && Files.exists(dir.resolve(DOCS_FILE));
    }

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
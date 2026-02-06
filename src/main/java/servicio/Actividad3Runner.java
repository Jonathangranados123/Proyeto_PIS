package servicio;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

public class Actividad3Runner {

    private final WordListService service = new WordListService();

    public void run(Path plainDir, Path outputDir, Path logFile) throws IOException {
        long programStart = System.nanoTime();

        List<Path> inputs = listTxtFiles(plainDir);
        if (inputs.isEmpty()) {
            throw new IllegalStateException("No se encontraron .txt en: " + plainDir);
        }

        Files.createDirectories(outputDir.toAbsolutePath().normalize());
        Path logAbs = logFile.toAbsolutePath().normalize();

        long processAllStart = System.nanoTime();

        try (BufferedWriter log = Files.newBufferedWriter(
                logAbs, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

            for (Path in : inputs) {
                Path inputAbs = in.toAbsolutePath().normalize();

                String outName = toWordsName(in.getFileName().toString());
                Path outFile = outputDir.resolve(outName);

                long t0 = System.nanoTime();
                try {
                    var words = service.extractSortedUniqueWords(in);
                    service.writeWords(outFile, words);

                    long t1 = System.nanoTime();
                    double seconds = (t1 - t0) / 1_000_000_000.0;

                    log.write(inputAbs.toString());
                    log.write("\t");
                    log.write(String.format(Locale.US, "%.2f", seconds));
                    log.newLine();
                } catch (Exception ex) {
                    log.write(inputAbs.toString());
                    log.write("\tERROR: " + ex.getClass().getSimpleName() + " - " + ex.getMessage());
                    log.newLine();
                }
            }

            long processAllEnd = System.nanoTime();
            long programEnd = System.nanoTime();

            double totalCreate = (processAllEnd - processAllStart) / 1_000_000_000.0;
            double totalProgram = (programEnd - programStart) / 1_000_000_000.0;

            log.newLine();
            log.write("tiempo total en crear el nuevo archivo: " + String.format(Locale.US, "%.2f", totalCreate) + " segundos");
            log.newLine();
            log.write("tiempo total de ejecucion: " + String.format(Locale.US, "%.2f", totalProgram) + " segundos");
            log.newLine();
        }
    }

    private List<Path> listTxtFiles(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        }
    }

    private String toWordsName(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".txt")) {
            return fileName.substring(0, fileName.length() - 4) + ".words.txt";
        }
        return fileName + ".words.txt";
    }
}

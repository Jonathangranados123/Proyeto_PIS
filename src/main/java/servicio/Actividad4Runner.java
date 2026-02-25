package servicio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

public class Actividad4Runner {

    public void run(Path wordsDir, Path outputDir) throws Exception {

        Files.createDirectories(outputDir);

        Path consolidatedFile = outputDir.resolve("consolidado.txt");
        Path logFile = outputDir.resolve("a4_matricula.txt");

        long startTotal = System.nanoTime();

        List<String> allWords = new ArrayList<>();

        try (var log = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8)) {

            long startConsolidado = System.nanoTime();

            try (Stream<Path> files = Files.list(wordsDir)) {

                for (Path file : files.toList()) {

                    if (!Files.isRegularFile(file)) continue;

                    long startFile = System.nanoTime();

                    try (Stream<String> lines =
                                 Files.lines(file, StandardCharsets.UTF_8)) {

                        lines
                                .map(String::trim)
                                .filter(s -> !s.isEmpty())
                                .forEach(word ->
                                        allWords.add(word.toLowerCase(Locale.ROOT))
                                );
                    }

                    long endFile = System.nanoTime();

                    double fileTime =
                            (endFile - startFile) / 1_000_000_000.0;

                    log.write(file.toAbsolutePath()
                            + "\t"
                            + String.format(Locale.US, "%.2f", fileTime));
                    log.newLine();
                }
            }

            // ordenar alfabéticamente
            Collections.sort(allWords);

            // escribir consolidado
            try (var writer =
                         Files.newBufferedWriter(consolidatedFile,
                                 StandardCharsets.UTF_8)) {

                for (String word : allWords) {
                    writer.write(word);
                    writer.newLine();
                }
            }

            long endConsolidado = System.nanoTime();
            long endTotal = System.nanoTime();

            double consolidadoTime =
                    (endConsolidado - startConsolidado) / 1_000_000_000.0;

            double totalTime =
                    (endTotal - startTotal) / 1_000_000_000.0;

            log.newLine();
            log.write("tiempo total en crear el archivo consolidado: "
                    + String.format(Locale.US, "%.2f", consolidadoTime)
                    + " segundos");
            log.newLine();
            log.write("tiempo total de ejecucion: "
                    + String.format(Locale.US, "%.2f", totalTime)
                    + " segundos");
        }

        System.out.println("Actividad 4 completada correctamente.");
    }
}
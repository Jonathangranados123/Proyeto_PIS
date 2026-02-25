package servicio;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class Actividad6Runner {

    private final DictionaryService service = new DictionaryService();

    public void run(Path wordsDir, Path outputDir) throws Exception {

        Files.createDirectories(outputDir);

        Path dictionaryFile = outputDir.resolve("diccionario.txt");
        Path logFile = outputDir.resolve("a6_matricula.txt");

        long startTotal = System.nanoTime();

        Map<Path, Double> fileTimes = new LinkedHashMap<>();

        Map<String, DictionaryService.TokenInfo> dictionary =
                service.buildDictionary(wordsDir, fileTimes);

        service.writeDictionary(dictionary, dictionaryFile);

        long endTotal = System.nanoTime();
        double totalTime =
                (endTotal - startTotal) / 1_000_000_000.0;

        // escribir log
        try (var log =
                     Files.newBufferedWriter(logFile,
                             StandardCharsets.UTF_8)) {

            for (var entry : fileTimes.entrySet()) {
                log.write(entry.getKey().toAbsolutePath()
                        + "\t"
                        + String.format(Locale.US, "%.2f", entry.getValue()));
                log.newLine();
            }

            log.newLine();
            log.write("Tiempo total de ejecucion del programa: "
                    + String.format(Locale.US, "%.2f", totalTime)
                    + " segundos");
        }

        System.out.println("Actividad 6 completada correctamente.");
    }
}
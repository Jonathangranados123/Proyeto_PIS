package servicio;



import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.Locale;

public class Actividad4Runner {

    private final ConsolidationService service = new ConsolidationService();

    public void run(Path wordsDir, Path outputFile, Path logFile) throws IOException {

        long programStart = System.nanoTime();
        long processStart = System.nanoTime();

        List<String> consolidated = service.consolidateWords(wordsDir);

        service.writeConsolidated(outputFile, consolidated);

        long processEnd = System.nanoTime();
        long programEnd = System.nanoTime();

        double processTime = (processEnd - processStart) / 1_000_000_000.0;
        double totalTime = (programEnd - programStart) / 1_000_000_000.0;

        try (BufferedWriter log = Files.newBufferedWriter(
                logFile,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING)) {

            log.write("tiempo total en crear el archivo consolidado: "
                    + String.format(Locale.US, "%.2f", processTime) + " segundos");
            log.newLine();
            log.write("tiempo total de ejecucion: "
                    + String.format(Locale.US, "%.2f", totalTime) + " segundos");
        }
    }
}
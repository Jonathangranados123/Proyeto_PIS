package servicio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class Actividad5Runner {

    private final ConsolidadoFrequencyService service = new ConsolidadoFrequencyService();

    public void run(Path consolidadoFile, Path outputDir) throws Exception {

        Files.createDirectories(outputDir);

        Path logFile = outputDir.resolve("a5_matricula.txt");

        try (var log = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8)) {

            long startTotal = System.nanoTime();

            long startCount = System.nanoTime();
            Map<String, Integer> freq = service.countFromConsolidado(consolidadoFile);
            long endCount = System.nanoTime();

            long startAlpha = System.nanoTime();
            service.writeAlphabetical(freq,
                    outputDir.resolve("frecuencia_alfabetica.txt"));
            long endAlpha = System.nanoTime();

            long startFreq = System.nanoTime();
            service.writeByFrequency(freq,
                    outputDir.resolve("frecuencia_por_repeticion.txt"));
            long endFreq = System.nanoTime();

            long endTotal = System.nanoTime();

            double countTime = (endCount - startCount) / 1_000_000_000.0;
            double alphaTime = (endAlpha - startAlpha) / 1_000_000_000.0;
            double freqTime = (endFreq - startFreq) / 1_000_000_000.0;
            double totalTime = (endTotal - startTotal) / 1_000_000_000.0;

            log.write("tiempo en contar palabras: "
                    + String.format("%.2f", countTime) + " segundos");
            log.newLine();

            log.write("tiempo en ordenar alfabeticamente: "
                    + String.format("%.2f", alphaTime) + " segundos");
            log.newLine();

            log.write("tiempo en ordenar por frecuencia: "
                    + String.format("%.2f", freqTime) + " segundos");
            log.newLine();
            log.newLine();

            log.write("tiempo total de ejecucion: "
                    + String.format("%.2f", totalTime) + " segundos");
        }

        System.out.println("Actividad 5 completada correctamente.");
    }
}
package servicio;

import modelo.entidades.ResultadoBenchmark;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.stream.Stream;

public class BenchmarkHTMLService {

    // Lee por streaming para no cargar archivos grandes completos en RAM.
    private static long readFully(Path file) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long total = 0;

        try (InputStream in = Files.newInputStream(file, StandardOpenOption.READ)) {
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
            }
        }
        return total;
    }

    public BenchmarkResult run(Path datasetDir, Path outputLog) throws IOException {
        long programStart = System.nanoTime();

        List<Path> htmlFiles = listHtmlFiles(datasetDir);

        long openAllStart = System.nanoTime();
        List<ResultadoBenchmark> results = new ArrayList<>(htmlFiles.size());

        for (Path file : htmlFiles) {
            long t0 = System.nanoTime();
            // “Abrir” = leer el archivo (si solo abres stream y no lees, el SO puede engañar el tiempo)
            readFully(file);
            long t1 = System.nanoTime();

            double seconds = (t1 - t0) / 1_000_000_000.0;
            results.add(new ResultadoBenchmark(file.toAbsolutePath().normalize(), seconds));
        }

        long openAllEnd = System.nanoTime();
        long programEnd = System.nanoTime();

        double totalOpenSeconds = (openAllEnd - openAllStart) / 1_000_000_000.0;
        double totalProgramSeconds = (programEnd - programStart) / 1_000_000_000.0;

        writeLog(outputLog, results, totalOpenSeconds, totalProgramSeconds);

        return new BenchmarkResult(results, totalOpenSeconds, totalProgramSeconds);
    }

    private List<Path> listHtmlFiles(Path datasetDir) throws IOException {
        try (Stream<Path> s = Files.list(datasetDir)) {
            // Si tu dataset tiene subcarpetas, cambia a Files.walk(datasetDir)
            return s.filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".html") || name.endsWith(".htm");
                    })
                    // Ordena para que salga 001,002,003...
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        }
    }

    private void writeLog(Path outputLog,
                          List<ResultadoBenchmark> results,
                          double totalOpenSeconds,
                          double totalProgramSeconds) throws IOException {

        Files.createDirectories(outputLog.toAbsolutePath().getParent());

        try (BufferedWriter w = Files.newBufferedWriter(outputLog,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING)) {

            // Ajusta formato según lo que pida tu profe (tab o espacios)
            for (ResultadoBenchmark r : results) {
                w.write(r.archivo().toString());
                w.write("\t");
                w.write(String.format(Locale.US, "%.2f", r.segundos()));
                w.newLine();
            }

            w.newLine();
            w.write("tiempo total en abrir los archivos: " + String.format(Locale.US, "%.2f", totalOpenSeconds) + " segundos");
            w.newLine();
            w.write("tiempo total de ejecucion: " + String.format(Locale.US, "%.2f", totalProgramSeconds) + " segundos");
            w.newLine();
        }
    }

    public record BenchmarkResult(List<ResultadoBenchmark> porArchivo,
                                  double totalAbrirArchivosSegundos,
                                  double totalProgramaSegundos) {}
}

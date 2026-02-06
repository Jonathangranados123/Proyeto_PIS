package servicio;


import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

public class Actividad2Runner {

    private final HtmlTagRemovalService remover = new HtmlTagRemovalService();

    public void run(Path datasetDir, Path outputDir, Path logFile) throws IOException {
        long programStart = System.nanoTime();

        List<Path> htmlFiles = listHtmlFiles(datasetDir);
        if (htmlFiles.isEmpty()) {
            throw new IllegalStateException("No se encontraron .html/.htm en: " + datasetDir);
        }

        Files.createDirectories(outputDir.toAbsolutePath().normalize());
        Path logAbs = logFile.toAbsolutePath().normalize();

        long removeAllStart = System.nanoTime();

        try (BufferedWriter log = Files.newBufferedWriter(
                logAbs, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

            for (Path html : htmlFiles) {
                Path inputAbs = html.toAbsolutePath().normalize();

                // Salida: mismo nombre pero en data/plain y extensión .txt
                String outName = toTxtName(html.getFileName().toString());
                Path outFile = outputDir.resolve(outName);

                long t0 = System.nanoTime();
                remover.removeHtmlTags(html, outFile);
                long t1 = System.nanoTime();

                double seconds = (t1 - t0) / 1_000_000_000.0;

                log.write(inputAbs.toString());
                log.write("\t");
                log.write(String.format(Locale.US, "%.2f", seconds));
                log.newLine();
            }

            long removeAllEnd = System.nanoTime();
            long programEnd = System.nanoTime();

            double totalRemove = (removeAllEnd - removeAllStart) / 1_000_000_000.0;
            double totalProgram = (programEnd - programStart) / 1_000_000_000.0;

            log.newLine();
            log.write("tiempo total en eliminar las etiquetas HTML: " + String.format(Locale.US, "%.2f", totalRemove) + " segundos");
            log.newLine();
            log.write("tiempo total de ejecucion: " + String.format(Locale.US, "%.2f", totalProgram) + " segundos");
            log.newLine();
        }
    }

    private List<Path> listHtmlFiles(Path datasetDir) throws IOException {
        // Si hay subcarpetas, cambia Files.list por Files.walk(datasetDir)
        try (Stream<Path> s = Files.list(datasetDir)) {
            return s.filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".html") || name.endsWith(".htm");
                    })
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        }
    }

    private String toTxtName(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html")) return fileName.substring(0, fileName.length() - 5) + ".txt";
        if (lower.endsWith(".htm"))  return fileName.substring(0, fileName.length() - 4) + ".txt";
        return fileName + ".txt";
    }
}

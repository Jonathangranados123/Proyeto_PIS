package servicio;

import java.nio.file.Path;
import java.util.Map;

public class Actividad5Runner {

    private final ConsolidadoFrequencyService service = new ConsolidadoFrequencyService();

    public void run(Path consolidadoFile, Path outputDir) throws Exception {

        long start = System.nanoTime();

        Map<String, Integer> freq = service.countFromConsolidado(consolidadoFile);

        service.writeAlphabetical(freq,
                outputDir.resolve("frecuencia_alfabetica.txt"));

        service.writeByFrequency(freq,
                outputDir.resolve("frecuencia_por_repeticion.txt"));

        long end = System.nanoTime();

        System.out.println("Total palabras distintas: " + freq.size());
        System.out.println("Tiempo total: " +
                ((end - start) / 1_000_000_000.0) + " segundos");
    }
}
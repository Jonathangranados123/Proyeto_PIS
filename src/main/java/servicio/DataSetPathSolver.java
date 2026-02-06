package servicio;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public final class DataSetPathSolver {

    private DataSetPathSolver() {}

    public static Path resolve() {
        // 1) Variable de entorno
        String env = System.getenv("DATASET_DIR");
        Path p = (env != null && !env.isBlank())
                ? Paths.get(env.trim())
                : Paths.get("data", "html"); // 2) Default relativo al proyecto

        return p.toAbsolutePath().normalize();
    }

    public static void validate(Path datasetDir) {
        if (!Files.exists(datasetDir) || !Files.isDirectory(datasetDir)) {
            throw new IllegalStateException(
                    "No se encontró el dataset en: " + datasetDir +
                            "\nSolución: crea la carpeta ./data/html y descomprime ahí, " +
                            "o configura la variable de entorno DATASET_DIR apuntando al folder."
            );
        }
    }
}

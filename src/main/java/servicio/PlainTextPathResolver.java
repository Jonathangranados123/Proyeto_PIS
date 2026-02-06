package servicio;

import java.nio.file.Files;
import java.nio.file.Path;

public final class PlainTextPathResolver {
    private PlainTextPathResolver() {}

    /**
     * Usa variable de entorno PLAIN_DIR si existe.
     * Si no, usa ./data/plain
     */
    public static Path resolve() {
        String env = System.getenv("PLAIN_DIR");
        Path dir = (env != null && !env.isBlank())
                ? Path.of(env.trim())
                : Path.of("data", "plain");
        return dir.toAbsolutePath().normalize();
    }

    public static void validate(Path dir) {
        if (!Files.exists(dir) || !Files.isDirectory(dir)) {
            throw new IllegalStateException(
                    "No se encontró la carpeta de textos limpios en: " + dir + "\n" +
                            "Asegúrate de haber generado la Actividad 2 (data/plain).\n" +
                            "O define PLAIN_DIR apuntando a tu carpeta plain."
            );
        }
    }
}

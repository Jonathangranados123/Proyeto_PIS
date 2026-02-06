package com.pis;

import servicio.Actividad3Runner;
import servicio.PlainTextPathResolver;

import java.nio.file.Path;

public class MainActividad3 {
    public static void main(String[] args) {
        try {
            Path plainDir = PlainTextPathResolver.resolve();
            PlainTextPathResolver.validate(plainDir);

            Path outputDir = Path.of("data", "words").toAbsolutePath().normalize();
            Path log = Path.of("a3_matricula.txt").toAbsolutePath().normalize();

            System.out.println("Plain dir usado: " + plainDir);
            new Actividad3Runner().run(plainDir, outputDir, log);

            System.out.println("Actividad 3 lista.");
            System.out.println("Salida de palabras en: " + outputDir);
            System.out.println("Log generado en: " + log);

        } catch (Exception e) {
            System.err.println("ERROR: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}

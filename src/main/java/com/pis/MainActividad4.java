package com.pis;


import servicio.Actividad4Runner;

import java.nio.file.Path;

public class MainActividad4 {

    public static void main(String[] args) {
        try {

            Path wordsDir = Path.of("data", "words").toAbsolutePath().normalize();
            Path outputFile = Path.of("data", "consolidated", "consolidado.txt")
                    .toAbsolutePath().normalize();
            Path logFile = Path.of("pruebajona.txt").toAbsolutePath().normalize();

            new Actividad4Runner().run(wordsDir, outputFile, logFile);

            System.out.println("Actividad 4 completada.");
            System.out.println("Archivo consolidado en: " + outputFile);

        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}
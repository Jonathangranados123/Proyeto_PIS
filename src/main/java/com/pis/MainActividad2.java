package com.pis;


import servicio.Actividad2Runner;
import servicio.DataSetPathSolver;

import java.nio.file.Path;

public class MainActividad2 {
    public static void main(String[] args) {
        try {
            Path datasetDir = DataSetPathSolver.resolve();
            DataSetPathSolver.validate(datasetDir);

            // Salida de archivos sin etiquetas:
            Path outputDir = Path.of("data", "plain").toAbsolutePath().normalize();

            // Log pedido por la actividad:
            Path log = Path.of("a2_al03060325").toAbsolutePath().normalize();

            new Actividad2Runner().run(datasetDir, outputDir, log);

            System.out.println("Actividad 2 lista.");
            System.out.println("Salida sin etiquetas en: " + outputDir);
            System.out.println("Log generado en: " + log);

        } catch (Exception e) {
            System.err.println("ERROR: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}

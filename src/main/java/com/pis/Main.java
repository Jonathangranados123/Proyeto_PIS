package com.pis;

import vista.VentanaPrincipal;

import java.awt.*;


import servicio.BenchmarkHTMLService;
import servicio.DataSetPathSolver;

import java.nio.file.Path;

public class Main {
    public static void main(String[] args) {
        try {
            Path datasetDir = DataSetPathSolver.resolve();
            DataSetPathSolver.validate(datasetDir);

            // Nombre pedido: a1_matricula.txt
            // Puedes ponerlo en el root del proyecto o en /logs
            Path log = Path.of("a1_al03060325.txt").toAbsolutePath().normalize();

            BenchmarkHTMLService service = new BenchmarkHTMLService();
            var result = service.run(datasetDir, log);

            System.out.println("Listo. Log generado en: " + log);
            System.out.println("Total abrir archivos: " + result.totalAbrirArchivosSegundos());
            System.out.println("Total programa: " + result.totalProgramaSegundos());

        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}

package com.pis;

import servicio.Actividad5Runner;

import java.nio.file.Path;

public class MainActividad5 {

    public static void main(String[] args) throws Exception {

        Path consolidado = Path.of("data/consolidated/consolidado.txt")
                .toAbsolutePath()
                .normalize();

        Path outputDir = Path.of("data/frequency")
                .toAbsolutePath()
                .normalize();

        new Actividad5Runner().run(consolidado, outputDir);

        System.out.println("Actividad 5 completada.");
    }
}
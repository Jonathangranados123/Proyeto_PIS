package com.pis;

import servicio.Actividad5Runner;

import java.nio.file.Path;

public class MainActividad5 {

    public static void main(String[] args) throws Exception {

        Path consolidado = Path.of("data/consolidated/consolidado.txt")
                .toAbsolutePath()
                .normalize();
        Path output = Path.of("data/frequency").toAbsolutePath();

        new Actividad5Runner().run(consolidado, output);

        System.out.println("Actividad completada.");
    }
}
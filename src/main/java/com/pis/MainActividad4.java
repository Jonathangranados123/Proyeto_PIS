package com.pis;

import servicio.Actividad4Runner;

import java.nio.file.Path;

public class MainActividad4 {

    public static void main(String[] args) throws Exception {

        Path wordsDir = Path.of("data/words")
                .toAbsolutePath()
                .normalize();

        Path outputDir = Path.of("data/consolidated")
                .toAbsolutePath()
                .normalize();

        new Actividad4Runner().run(wordsDir, outputDir);
    }
}
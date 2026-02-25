package com.pis;

import servicio.Actividad6Runner;

import java.nio.file.Path;

public class MainActividad6 {

    public static void main(String[] args) throws Exception {

        Path wordsDir = Path.of("data/words")
                .toAbsolutePath()
                .normalize();

        Path outputDir = Path.of("data/dictionary")
                .toAbsolutePath()
                .normalize();

        new Actividad6Runner().run(wordsDir, outputDir);
    }
}
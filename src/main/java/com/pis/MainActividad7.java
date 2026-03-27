package com.pis;

import servicio.Actividad7Runner;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

public class MainActividad7 {

    public static void main(String[] args) {
        // args:
        // 0: matricula (opcional)
        // 1: plainDir (opcional)
        // 2: dataDir  (opcional)

        String matricula = (args.length >= 1) ? args[0] : "matricula";
        Path dataDir = (args.length >= 3) ? Paths.get(args[2]) : Paths.get("data");
        Path plainDir = (args.length >= 2) ? Paths.get(args[1]) : dataDir.resolve("plain");

        Actividad7Runner runner = new Actividad7Runner();

        try {
            runner.run(plainDir, dataDir, matricula);
            System.out.println("Actividad 7 lista ✅  (Salida en: " + dataDir.resolve("a7").toAbsolutePath() + ")");
        } catch (IOException e) {
            System.err.println("Error ejecutando Actividad 7: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
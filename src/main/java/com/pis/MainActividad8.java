package com.pis;
import servicio.Actividad8Runner;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

public class MainActividad8 {

    public static void main(String[] args) {
        // args:
        // 0: matricula (opcional)
        // 1: plainDir (opcional)
        // 2: dataDir  (opcional)

        String matricula = (args.length >= 1) ? args[0] : "matricula";
        Path dataDir = (args.length >= 3) ? Paths.get(args[2]) : Paths.get("data");
        Path plainDir = (args.length >= 2) ? Paths.get(args[1]) : dataDir.resolve("plain");

        Actividad8Runner runner = new Actividad8Runner();
        try {
            runner.run(plainDir, dataDir, matricula);
            System.out.println("Actividad 8 lista ✅  (Salida en: " + dataDir.resolve("a8").toAbsolutePath() + ")");
        } catch (IOException e) {
            System.err.println("Error ejecutando Actividad 8: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
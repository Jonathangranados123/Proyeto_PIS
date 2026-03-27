package com.pis;

import servicio.Actividad9Runner;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

public class MainActividad9 {
    public static void main(String[] args) {
        // args:
        // 0: matricula (opcional)
        // 1: plainDir (opcional)
        // 2: dataDir  (opcional)
        // 3: stoplist (opcional) -> default: data/stoplist.txt

        String matricula = (args.length >= 1) ? args[0] : "matricula";
        Path dataDir = (args.length >= 3) ? Paths.get(args[2]) : Paths.get("data");
        Path plainDir = (args.length >= 2) ? Paths.get(args[1]) : dataDir.resolve("plain");
        Path stoplist = (args.length >= 4) ? Paths.get(args[3]) : dataDir.resolve("stoplist.txt");

        Actividad9Runner runner = new Actividad9Runner();
        try {
            runner.run(plainDir, dataDir, matricula, stoplist);
            System.out.println("Actividad 9 lista (salida en): " + dataDir.resolve("a9").toAbsolutePath());
        } catch (IOException e) {
            System.err.println("Error ejecutando Actividad 9: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
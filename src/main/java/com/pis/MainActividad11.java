package com.pis;

import servicio.Actividad11Runner;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

public class MainActividad11 {

    public static void main(String[] args) {
        // args:
        // 0: matricula (opcional)
        // 1: plainDir (opcional) -> default data/plain
        // 2: dataDir  (opcional) -> default data
        // 3: stoplist (opcional) -> default data/stoplist.txt (si no existe, se ignora)

        String matricula = (args.length >= 1) ? args[0] : "matricula";
        Path dataDir = (args.length >= 3) ? Paths.get(args[2]) : Paths.get("data");
        Path plainDir = (args.length >= 2) ? Paths.get(args[1]) : dataDir.resolve("plain");
        Path stoplist = (args.length >= 4) ? Paths.get(args[3]) : dataDir.resolve("stoplist.txt");

        Actividad11Runner runner = new Actividad11Runner();
        try {
            runner.run(plainDir, dataDir, matricula, stoplist);
            System.out.println("Actividad 11 lista (salida en): " + dataDir.resolve("a11").toAbsolutePath());
        } catch (IOException e) {
            System.err.println("Error ejecutando Actividad 11: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
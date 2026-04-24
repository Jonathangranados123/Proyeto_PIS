package com.pis;


import servicio.Actividad12Runner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class MainActividad12 {

    public static void main(String[] args) {

        // Rutas default del proyecto
        Path dataDir = Paths.get("data");
        Path plainDir = dataDir.resolve("plain");
        Path stoplist = dataDir.resolve("stoplist.txt");

        // 1) Pedir palabras hasta que el usuario termine
        Scanner sc = new Scanner(System.in);
        LinkedHashSet<String> words = new LinkedHashSet<>();

        while (true) {
            System.out.print("Ingresa una palabra (ENTER para terminar): ");
            String w = sc.nextLine();
            if (w == null) break;

            w = w.trim();
            if (w.isEmpty() || w.equalsIgnoreCase("salir")) break;

            words.add(w);
        }

        if (words.isEmpty()) {
            System.out.println("No ingresaste palabras.");
            return;
        }

        Actividad12Runner runner = new Actividad12Runner();

        try {
            // 2) Al terminar la captura, aseguro que existan ambos índices
            runner.ensureBothIndexes(plainDir, dataDir, stoplist);

            // 3) Acumular resultados (para consola y archivo)
            StringBuilder sb = new StringBuilder();
            sb.append("RESULTADOS DE BUSQUEDA\n");
            sb.append("Total palabras: ").append(words.size()).append("\n\n");

            for (String word : words) {
                List<String> lines = runner.retrieveBoth(dataDir, word);

                for (String line : lines) {
                    System.out.println(line);     // consola
                    sb.append(line).append("\n"); // archivo
                }

                System.out.println("--------------------------------------------------");
                sb.append("--------------------------------------------------\n");
            }

            // 4) Guardar archivo de resultados
            Path resultsPath = dataDir.resolve("a12").resolve("resultados_busqueda.txt");
            Files.createDirectories(resultsPath.getParent());
            Files.writeString(resultsPath, sb.toString(), StandardCharsets.UTF_8);

            System.out.println("Resultados guardados en: " + resultsPath.toAbsolutePath());

        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
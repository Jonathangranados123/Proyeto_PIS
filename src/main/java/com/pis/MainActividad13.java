package com.pis;


import servicio.Actividad13Runner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class MainActividad13 {

    public static void main(String[] args) {

        Path dataDir = Paths.get("data");
        Path plainDir = dataDir.resolve("plain");
        Path stoplist = dataDir.resolve("stoplist.txt");

        Scanner sc = new Scanner(System.in);
        List<String> queries = new ArrayList<>();

        // 1) Captura de consultas (cada línea puede tener 1 o varios tokens)
        while (true) {
            System.out.print("Ingresa una palabra o varias (ENTER para terminar): ");
            String line = sc.nextLine();
            if (line == null) break;
            line = line.trim();
            if (line.isEmpty() || line.equalsIgnoreCase("salir")) break;
            queries.add(line);
        }

        if (queries.isEmpty()) {
            System.out.println("No ingresaste consultas.");
            return;
        }

        Actividad13Runner runner = new Actividad13Runner();

        try {
            // 2) Al terminar de capturar, generar índices (si faltan)
            runner.ensureIndexes(plainDir, dataDir, stoplist);

            // 3) Ejecutar búsquedas optimizadas y acumular salida
            StringBuilder sb = new StringBuilder();
            sb.append("RESULTADOS BUSQUEDA OPTIMIZADA (TOP 10)\n");
            sb.append("Total consultas: ").append(queries.size()).append("\n\n");

            for (int i = 0; i < queries.size(); i++) {
                String q = queries.get(i);

                List<String> lines = runner.queryOptimizada(dataDir, q);
                for (String s : lines) {
                    System.out.println(s);
                    sb.append(s).append("\n");
                }

                System.out.println("--------------------------------------------------");
                sb.append("--------------------------------------------------\n");
            }

            // 4) Guardar archivo de resultados
            Path out = dataDir.resolve("a13").resolve("resultados_busqueda_optimizada.txt");
            Files.createDirectories(out.getParent());
            Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);

            System.out.println("Resultados guardados en: " + out.toAbsolutePath());

        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
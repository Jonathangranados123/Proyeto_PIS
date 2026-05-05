package com.pis.web;

import org.springframework.stereotype.Service;
import servicio.Actividad13Runner;

import jakarta.annotation.PostConstruct;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@Service
public class SearchService {

    private final Actividad13Runner runner = new Actividad13Runner();

    private final Path dataDir = Paths.get("data");
    private final Path plainDir = dataDir.resolve("plain");
    private final Path stoplist = dataDir.resolve("stoplist.txt");

    @PostConstruct
    public void init() throws Exception {
        // Genera stop/nostop si faltan (no rebuild)
        runner.ensureIndexes(plainDir, dataDir, stoplist, false);
    }

    public List<String> search(String q) throws Exception {
        return runner.queryOptimizada(dataDir, q);
    }
}
package com.pis.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Controller
public class SearchController {

    private final SearchService service;

    public SearchController(SearchService service) {
        this.service = service;
    }

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @GetMapping("/search")
    public String search(@RequestParam(name = "q", required = false) String q, Model model) throws Exception {
        if (q == null) q = "";
        q = q.trim();

        model.addAttribute("query", q);

        if (q.isEmpty()) {
            model.addAttribute("stopResults", List.of());
            model.addAttribute("nostopResults", List.of());
            return "results";
        }

        // runner devuelve líneas; aquí las separamos en 2 listas (stop y nostop)
        List<String> lines = service.search(q);

        ParsedResults parsed = parse(lines);

        model.addAttribute("stopResults", parsed.stop);
        model.addAttribute("nostopResults", parsed.nostop);

        return "results";
    }

    // -------- parsing simple del output del runner --------
    // Espera líneas tipo:
    // "1. 004.html (score=...)"  -> extrae "004.html"
    // y arma links /files/004.html

    static class Item {
        public final String name;
        public final String link;
        public final String score;
        Item(String name, String link, String score) {
            this.name = name;
            this.link = link;
            this.score = score;
        }
    }

    static class ParsedResults {
        List<Item> stop = new ArrayList<>();
        List<Item> nostop = new ArrayList<>();
    }

    private ParsedResults parse(List<String> lines) {
        ParsedResults r = new ParsedResults();
        List<Item> current = null;

        for (String s : lines) {
            if (s == null) continue;

            if (s.contains("=== TOP 10 (CON stoplist) ===")) {
                current = r.stop;
                continue;
            }
            if (s.contains("=== TOP 10 (SIN stoplist) ===")) {
                current = r.nostop;
                continue;
            }

            // líneas de items
            if (current != null && s.matches("^\\d+\\.\\s+.*")) {
                // ejemplo: "1. 004.html (score=12.3456)"
                String rest = s.substring(s.indexOf('.') + 1).trim();

                String name = rest;
                String score = "";

                int scoreIdx = rest.indexOf("(score=");
                if (scoreIdx >= 0) {
                    name = rest.substring(0, scoreIdx).trim();
                    score = rest.substring(scoreIdx).replace("(", "").replace(")", "").trim(); // score=...
                }

                String link = "/files/" + name; // gracias a WebConfig
                current.add(new Item(name, link, score));
            }
        }

        return r;
    }
}
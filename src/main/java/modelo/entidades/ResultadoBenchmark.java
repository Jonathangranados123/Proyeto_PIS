package modelo.entidades;

import java.nio.file.Path;

public record ResultadoBenchmark(Path archivo, double segundos) {}

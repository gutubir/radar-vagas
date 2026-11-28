package dev.gutubir.radar.match;

import dev.gutubir.radar.vaga.Faixa;
import java.util.List;

public record Classificacao(Faixa faixa, List<String> faltando, List<String> emEstudo) {}

package dev.gutubir.radar.match;

import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.tech.Requisitos;
import dev.gutubir.radar.vaga.Faixa;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Regra do design: só as obrigatórias decidem. USA/BASICO = tem; ESTUDO = meio ponto.
 * Combina: falta até 0,5 (uma em estudo). Parcial: até 2. Fora: mais que isso, ou nenhuma obrigatória atendida.
 */
@Component
public class Classificador {

    public Classificacao classificar(Requisitos req, Perfil perfil) {
        List<String> faltando = new ArrayList<>();
        List<String> emEstudo = new ArrayList<>();
        int tem = 0;
        for (String tech : req.obrigatorias()) {
            Optional<Nivel> nivel = perfil.nivelDe(tech);
            if (nivel.isEmpty()) {
                faltando.add(tech);
            } else if (nivel.get() == Nivel.ESTUDO) {
                emEstudo.add(tech);
            } else {
                tem++;
            }
        }
        if (req.obrigatorias().isEmpty()) {
            return new Classificacao(Faixa.PARCIAL, faltando, emEstudo);
        }
        double falta = faltando.size() + 0.5 * emEstudo.size();
        Faixa faixa;
        if (tem == 0 && emEstudo.isEmpty()) {
            faixa = Faixa.FORA;
        } else if (falta <= 0.5) {
            faixa = Faixa.COMBINA;
        } else if (falta <= 2) {
            faixa = Faixa.PARCIAL;
        } else {
            faixa = Faixa.FORA;
        }
        // Sem seções na descrição, tecnologias citadas de passagem ("nosso ecossistema usa...") contam como
        // obrigatórias; para não esconder uma vaga boa por isso, ela vai no máximo para Parcial.
        if (faixa == Faixa.FORA && !req.temSecoes() && (tem > 0 || !emEstudo.isEmpty())) {
            faixa = Faixa.PARCIAL;
        }
        return new Classificacao(faixa, faltando, emEstudo);
    }
}

package dev.gutubir.radar.preparar;

import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.tech.DicionarioTech;
import java.util.List;
import org.springframework.stereotype.Component;

/** Garante a regra principal: nenhum texto gerado cita tecnologia que não está no perfil. */
@Component
public class ChecagemVerdade {

    private final DicionarioTech dicionario;

    public ChecagemVerdade(DicionarioTech dicionario) {
        this.dicionario = dicionario;
    }

    /** Tecnologias citadas no texto que não aparecem no perfil (nem em habilidades, projetos ou experiências). */
    public List<String> verificar(String texto, Perfil perfil) {
        var conhecidas = perfil.todasTecnologias();
        return dicionario.canonicas(texto).stream().filter(t -> !conhecidas.contains(t)).toList();
    }
}

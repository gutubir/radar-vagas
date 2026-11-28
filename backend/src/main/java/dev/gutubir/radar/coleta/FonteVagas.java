package dev.gutubir.radar.coleta;

import dev.gutubir.radar.vaga.Vaga;
import java.io.IOException;
import java.util.List;

/** Um site de onde a coleta automática busca vagas, sem login. */
public interface FonteVagas {

    String nome();

    List<Vaga> buscar() throws IOException, InterruptedException;
}

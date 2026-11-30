package dev.gutubir.radar.perfil;

import dev.gutubir.radar.tech.DicionarioTech;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Lê o perfil.yaml, relê sozinho quando o arquivo muda e troca apelidos pelos nomes do dicionário
 * ("Postgres" vira "PostgreSQL"), para o perfil e as vagas falarem a mesma língua.
 */
@Service
public class PerfilService {

    private final Path arquivo;
    private final DicionarioTech dicionario;
    private Perfil cache;
    private FileTime lidoEm;
    private List<String> desconhecidos = List.of();

    @Autowired
    public PerfilService(@Value("${radar.home}") String home, DicionarioTech dicionario) {
        this(criarSeFaltar(Path.of(home)), dicionario);
    }

    /**
     * O perfil.yaml fica fora do Git (tem dados pessoais). Quem baixa o projeto recebe o perfil.exemplo.yaml:
     * na primeira vez ele vira o perfil.yaml, para editar. Um perfil.yaml que já existe nunca é tocado.
     */
    static Path criarSeFaltar(Path home) {
        Path perfil = home.resolve("perfil.yaml");
        Path exemplo = home.resolve("perfil.exemplo.yaml");
        try {
            if (!Files.exists(perfil) && Files.exists(exemplo)) {
                Files.copy(exemplo, perfil);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Não consegui criar " + perfil + " a partir do exemplo", e);
        }
        return perfil;
    }

    public PerfilService(Path arquivo, DicionarioTech dicionario) {
        this.arquivo = arquivo;
        this.dicionario = dicionario;
    }

    public PerfilService(Path arquivo) {
        this(arquivo, new DicionarioTech());
    }

    public synchronized Perfil atual() {
        try {
            FileTime mod = Files.getLastModifiedTime(arquivo);
            if (cache == null || !mod.equals(lidoEm)) {
                cache = canonizar(PerfilLoader.carregar(arquivo));
                lidoEm = mod;
            }
            return cache;
        } catch (IOException e) {
            throw new UncheckedIOException("Não achei o perfil em " + arquivo.toAbsolutePath(), e);
        }
    }

    /** Nomes de tecnologia do perfil que o dicionário não conhece (não serão comparados com as vagas). */
    public synchronized List<String> nomesDesconhecidos() {
        atual();
        return desconhecidos;
    }

    public Path arquivo() {
        return arquivo;
    }

    private Perfil canonizar(Perfil p) {
        var fora = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        Map<String, Nivel> habilidades = new LinkedHashMap<>();
        p.habilidades().forEach((nome, nivel) -> habilidades.merge(nome(nome, fora), nivel,
                (a, b) -> a.compareTo(b) <= 0 ? a : b));
        List<Perfil.Projeto> projetos = p.projetos().stream().map(x -> new Perfil.Projeto(x.nome(), x.contexto(),
                x.descricao(), x.tecnologias().stream().map(t -> nome(t, fora)).toList(), x.links())).toList();
        List<Perfil.Experiencia> experiencias = p.experiencias().stream().map(x -> new Perfil.Experiencia(x.empresa(),
                x.cargo(), x.inicio(), x.fim(), x.bullets(), x.tecnologias().stream().map(t -> nome(t, fora)).toList()))
                .toList();
        desconhecidos = List.copyOf(fora);
        return new Perfil(p.contato(), p.resumo(), p.formacao(), experiencias, projetos, habilidades, p.idiomas(),
                p.complementares(), p.respostas(), p.gupy(), p.principais().stream().map(t -> nome(t, fora)).toList());
    }

    private String nome(String original, TreeSet<String> fora) {
        String c = dicionario.canonizar(original);
        if (!dicionario.conhece(c)) {
            fora.add(c);
        }
        return c;
    }
}

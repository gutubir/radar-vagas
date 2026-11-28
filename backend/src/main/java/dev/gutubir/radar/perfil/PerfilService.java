package dev.gutubir.radar.perfil;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Lê o perfil.yaml e relê sozinho quando o arquivo muda. */
@Service
public class PerfilService {

    private final Path arquivo;
    private Perfil cache;
    private FileTime lidoEm;

    @Autowired
    public PerfilService(@Value("${radar.home}") String home) {
        this(Path.of(home, "perfil.yaml"));
    }

    public PerfilService(Path arquivo) {
        this.arquivo = arquivo;
    }

    public synchronized Perfil atual() {
        try {
            FileTime mod = Files.getLastModifiedTime(arquivo);
            if (cache == null || !mod.equals(lidoEm)) {
                cache = PerfilLoader.carregar(arquivo);
                lidoEm = mod;
            }
            return cache;
        } catch (IOException e) {
            throw new UncheckedIOException("Não achei o perfil em " + arquivo.toAbsolutePath(), e);
        }
    }

    public Path arquivo() {
        return arquivo;
    }
}

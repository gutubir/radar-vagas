package dev.gutubir.radar.tech;

import dev.gutubir.radar.coleta.Textos;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Separa as tecnologias da vaga em obrigatórias e desejáveis olhando os títulos de seção
 * ("Requisitos", "Diferenciais", "Benefícios"...). Sem seções, tudo conta como obrigatório.
 */
@Component
public class ExtratorTech {

    private enum Modo { OBRIGATORIA, DESEJAVEL, IGNORAR }

    private static final Pattern DESEJAVEL = Pattern.compile(
            "diferencia|desejave|desejado|seria (legal|otimo|bom)|sera um|plus|nice to have|bonus|extras?\\b");
    private static final Pattern OBRIGATORIA = Pattern.compile(
            "requisito|obrigatori|o que esperamos|o que voce precisa|precisamos que|qualificac|competencias|"
                    + "conhecimentos|responsabilidades|atividades|o que voce vai fazer|stack|tecnologias");
    private static final Pattern IGNORAR = Pattern.compile(
            "beneficio|sobre a empresa|sobre nos|quem somos|nossa cultura|etapas do processo|o que oferecemos");
    /** Título de seção: linha curta, opcionalmente terminada em ":" com conteúdo depois. */
    private static final Pattern CABECALHO = Pattern.compile("^\\s*([^:]{2,60}):\\s*(.*)$");

    private final DicionarioTech dicionario;

    public ExtratorTech(DicionarioTech dicionario) {
        this.dicionario = dicionario;
    }

    public Requisitos extrair(String descricao) {
        Set<String> obrig = new LinkedHashSet<>();
        Set<String> desej = new LinkedHashSet<>();
        Modo modo = Modo.OBRIGATORIA;
        for (String linha : (descricao == null ? "" : descricao).split("\\R")) {
            String conteudo = linha;
            Matcher m = CABECALHO.matcher(linha);
            String cabecalho = m.matches() ? m.group(1) : (linha.strip().length() <= 60 ? linha : null);
            if (cabecalho != null) {
                Modo novo = modoDe(Textos.normalizar(cabecalho));
                if (novo != null) {
                    modo = novo;
                    conteudo = m.matches() ? m.group(2) : "";
                }
            }
            if (modo == Modo.IGNORAR) {
                continue;
            }
            Set<String> achadas = dicionario.canonicas(conteudo);
            (modo == Modo.OBRIGATORIA ? obrig : desej).addAll(achadas);
        }
        desej.removeAll(obrig);
        return new Requisitos(new ArrayList<>(obrig), new ArrayList<>(desej));
    }

    private static Modo modoDe(String cabecalho) {
        if (DESEJAVEL.matcher(cabecalho).find()) {
            return Modo.DESEJAVEL;
        }
        if (IGNORAR.matcher(cabecalho).find()) {
            return Modo.IGNORAR;
        }
        if (OBRIGATORIA.matcher(cabecalho).find()) {
            return Modo.OBRIGATORIA;
        }
        return null;
    }
}

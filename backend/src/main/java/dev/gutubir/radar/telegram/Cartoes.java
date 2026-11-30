package dev.gutubir.radar.telegram;

import static dev.gutubir.radar.telegram.TelegramApi.html;

import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.perfil.PerfilService;
import dev.gutubir.radar.salario.EstimadorSalario;
import dev.gutubir.radar.salario.Salario;
import dev.gutubir.radar.telegram.TelegramApi.Botao;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Vaga;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Como uma vaga aparece no celular: o texto do cartão e os botões que fazem sentido na situação dela. */
@Component
public class Cartoes {

    private final Function<Vaga, String> salario;
    private final Supplier<Perfil> perfil;

    @Autowired
    public Cartoes(EstimadorSalario salarios, PerfilService perfis) {
        this(v -> salarioTexto(salarios, v), perfis::atual);
    }

    public Cartoes(Function<Vaga, String> salario, Supplier<Perfil> perfil) {
        this.salario = salario;
        this.perfil = perfil;
    }

    /** Faixa, cargo, empresa/local/salário, o que falta e o link. */
    public String texto(Vaga v) {
        StringBuilder s = new StringBuilder();
        s.append(switch (v.faixa() == null ? Faixa.PARCIAL : v.faixa()) {
            case COMBINA -> "✅ Combina";
            case PARCIAL -> "🟡 Quase lá";
            case FORA -> "⚪ Fora do seu perfil";
        }).append("\n<b>").append(html(v.titulo())).append("</b>\n").append(html(linha(v))).append("\n");
        String falta = falta(v);
        if (!falta.isEmpty()) {
            s.append(html(falta)).append("\n");
        }
        if (v.status() != Status.NOVA) {
            s.append("Situação: <i>").append(rotulo(v.status())).append("</i>\n");
        }
        if (v.url().startsWith("http")) {
            s.append("<a href=\"").append(html(v.url())).append("\">Abrir vaga</a>");
        }
        return s.toString().strip();
    }

    /** "Falta: Kubernetes", "Falta (estudando): C#" ou as duas juntas. Vazio quando não falta nada. */
    public String falta(Vaga v) {
        List<String> estudando = estudando(v);
        List<String> partes = new ArrayList<>();
        if (!v.faltando().isEmpty()) {
            partes.add("Falta: " + String.join(", ", v.faltando()));
        }
        if (!estudando.isEmpty()) {
            partes.add((partes.isEmpty() ? "Falta (estudando): " : "estudando: ") + String.join(", ", estudando));
        }
        return String.join(" · ", partes);
    }

    public List<String> estudando(Vaga v) {
        try {
            Perfil p = perfil.get();
            return p == null ? List.of() : p.emEstudo(v.obrigatorias());
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /** "DB1 Group · Remoto · R$ 3.000 a 5.000 (estimativa)". */
    public String linha(Vaga v) {
        List<String> partes = new ArrayList<>();
        if (v.empresa() != null && !v.empresa().isBlank()) {
            partes.add(v.empresa());
        }
        String cidade = v.cidade() == null || v.cidade().isBlank() ? "" : " em " + v.cidade();
        partes.add(switch (v.modelo() == null ? "" : v.modelo()) {
            case "remoto" -> "Remoto";
            case "exterior" -> "🌎 Remoto no exterior (vaga gringa)";
            case "hibrido" -> "Híbrido" + cidade;
            default -> "Presencial" + cidade;
        });
        String s = salario.apply(v);
        if (s != null) {
            partes.add(s);
        }
        return String.join(" · ", partes);
    }

    /**
     * Botões do cartão. {@code anterior} é a situação de antes do último clique (null se a mensagem é nova): com ela
     * aparece "Desfazer".
     */
    public static List<List<Botao>> botoes(Vaga v, Status anterior) {
        List<List<Botao>> linhas = new ArrayList<>();
        String id = v.id();
        switch (v.status()) {
            case NOVA, PREPARADA -> {
                linhas.add(List.of(Botao.acao("✅ Candidatei", "c:" + id), Botao.acao("🗑 Descartar", "d:" + id)));
                linhas.add(List.of(Botao.acao("📄 Currículo", "p:" + id)));
            }
            case CANDIDATADO -> linhas.add(List.of(Botao.acao("📄 Currículo", "p:" + id)));
            default -> {
            }
        }
        if (anterior != null && anterior != v.status()) {
            linhas.add(List.of(Botao.acao("↩️ Desfazer", "u:" + id + ":" + anterior.name())));
        }
        return linhas;
    }

    public static String rotulo(Status s) {
        return switch (s) {
            case NOVA -> "Nova";
            case PREPARADA -> "Preparada";
            case CANDIDATADO -> "Candidatei";
            case TESTE -> "Teste técnico";
            case ENTREVISTA -> "Entrevista";
            case PROPOSTA -> "Proposta";
            case RECUSADO -> "Recusado";
            case DESCARTADA -> "Descartada";
            case ENCERRADA -> "Encerrada pela empresa";
        };
    }

    static String salarioTexto(EstimadorSalario salarios, Vaga v) {
        try {
            Salario s = salarios.estimar(v);
            NumberFormat n = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR"));
            String faixa = s.min() == s.max() ? "R$ " + n.format(s.min())
                    : "R$ " + n.format(s.min()) + " a " + n.format(s.max());
            return faixa + (s.informado() ? "" : " (estimativa)");
        } catch (Exception e) {
            return null;
        }
    }
}

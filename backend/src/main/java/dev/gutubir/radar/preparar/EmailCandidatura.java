package dev.gutubir.radar.preparar;

import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Vaga;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Rascunho do e-mail para vagas que pedem o currículo por e-mail. Só usa o que está no perfil e na vaga;
 * o Radar nunca envia: você revisa, anexa o PDF e clica em enviar.
 */
public final class EmailCandidatura {

    /** destinatario é null quando a descrição da vaga não traz um e-mail. */
    public record Email(String destinatario, String assunto, String texto, String anexo) {}

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Set<String> SEM_EMPRESA = Set.of("", "empresa nao informada", "empresa não informada",
            "confidencial");

    private EmailCandidatura() {}

    public static Email montar(Perfil perfil, Vaga vaga) {
        String nome = perfil.contato() == null || perfil.contato().nome() == null ? "" : perfil.contato().nome();
        String cargo = cargo(vaga.titulo(), vaga.empresa());
        String assunto = "Candidatura - " + cargo + (nome.isBlank() ? "" : " - " + nome);

        var t = new StringBuilder();
        String empresa = vaga.empresa() == null ? "" : vaga.empresa().strip();
        t.append(SEM_EMPRESA.contains(empresa.toLowerCase(Locale.ROOT)) ? "Olá,"
                : "Olá, equipe de Recrutamento da " + empresa + ",");
        t.append("\n\nVi a vaga de ").append(cargo).append(" e gostaria de me candidatar.");

        List<String> tecs = tecnologiasQueTenho(perfil, vaga);
        if (!tecs.isEmpty()) {
            t.append("\n\nTenho experiência com ").append(juntar(tecs)).append(", que a vaga pede.");
            Perfil.Projeto p = projetoMaisParecido(perfil, tecs);
            if (p != null) {
                t.append(" Um exemplo é o projeto ").append(p.nome());
                if (!p.links().isEmpty()) {
                    t.append(" (").append(p.links().get(0)).append(")");
                }
                t.append(".");
            }
        }
        t.append("\n\nEnvio meu currículo em anexo e fico à disposição para uma conversa.");
        t.append("\n\nAtenciosamente,\n").append(nome);
        String contatos = contatos(perfil.contato());
        if (!contatos.isEmpty()) {
            t.append("\n").append(contatos);
        }
        return new Email(destinatario(vaga.descricao()), assunto, t.toString().strip(),
                PreparoService.nomePdf(perfil));
    }

    /** O título do anúncio sem "[Remoto]", "REF#123", emojis nem o nome da empresa no fim. */
    static String cargo(String titulo, String empresa) {
        String t = titulo == null ? "" : titulo;
        t = t.replaceAll("^(\\s*\\[[^\\]]*\\])+", "");
        t = t.replaceAll("(?i)\\s*[|\\-–—]?\\s*ref\\.?\\s*#?\\s*\\d+\\s*$", "");
        t = t.replaceAll("[\\p{So}\\p{Cn}\\uFE0F\\u200D]+", "");
        t = t.strip();
        if (empresa != null && !empresa.isBlank()) {
            var fim = Pattern.compile("\\s*[|\\-–—@]\\s*" + Pattern.quote(empresa.strip()) + "\\s*$",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(t);
            if (fim.find() && fim.start() > 0) {
                t = t.substring(0, fim.start());
            }
        }
        return t.strip().isEmpty() ? (titulo == null ? "" : titulo.strip()) : t.strip();
    }

    static String destinatario(String descricao) {
        if (descricao == null) {
            return null;
        }
        var m = EMAIL.matcher(descricao);
        while (m.find()) {
            String e = m.group();
            if (!e.toLowerCase(Locale.ROOT).matches("(no-?reply|nao-?responda).*")) {
                return e;
            }
        }
        return null;
    }

    /** As que a vaga pede (obrigatórias primeiro) e que você usa ou conhece: nunca as que está estudando. */
    private static List<String> tecnologiasQueTenho(Perfil perfil, Vaga vaga) {
        var todas = new LinkedHashSet<String>();
        todas.addAll(vaga.obrigatorias());
        todas.addAll(vaga.desejaveis());
        var out = new ArrayList<String>();
        for (String tec : todas) {
            var nivel = perfil.nivelDe(tec);
            if (nivel.isPresent() && nivel.get() != Nivel.ESTUDO) {
                out.add(tec);
            }
            if (out.size() == 3) {
                break;
            }
        }
        return out;
    }

    private static Perfil.Projeto projetoMaisParecido(Perfil perfil, List<String> tecs) {
        Perfil.Projeto melhor = null;
        long melhorQtd = 0;
        for (Perfil.Projeto p : perfil.projetos()) {
            long qtd = p.tecnologias().stream().filter(x -> tecs.stream().anyMatch(x::equalsIgnoreCase)).count();
            if (qtd > melhorQtd) {
                melhor = p;
                melhorQtd = qtd;
            }
        }
        return melhor;
    }

    private static String juntar(List<String> itens) {
        if (itens.size() == 1) {
            return itens.get(0);
        }
        return String.join(", ", itens.subList(0, itens.size() - 1)) + " e " + itens.get(itens.size() - 1);
    }

    private static String contatos(Perfil.Contato c) {
        if (c == null) {
            return "";
        }
        var partes = new ArrayList<String>();
        for (String s : new String[] {c.telefone(), c.linkedin(), c.github()}) {
            if (s != null && !s.isBlank()) {
                partes.add(s.strip());
            }
        }
        return String.join(" · ", partes);
    }
}

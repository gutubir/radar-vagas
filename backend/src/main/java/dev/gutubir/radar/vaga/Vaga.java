package dev.gutubir.radar.vaga;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

/**
 * Uma vaga coletada. {@code modelo} é "remoto", "hibrido" ou "presencial".
 * Listas nunca são null.
 */
public record Vaga(
        String id,
        String fonte,
        String titulo,
        String empresa,
        String cidade,
        String uf,
        String modelo,
        String url,
        String descricao,
        Instant publicadaEm,
        Instant coletadaEm,
        List<String> obrigatorias,
        List<String> desejaveis,
        Faixa faixa,
        List<String> faltando,
        Status status) {

    public Vaga {
        obrigatorias = obrigatorias == null ? List.of() : List.copyOf(obrigatorias);
        desejaveis = desejaveis == null ? List.of() : List.copyOf(desejaveis);
        faltando = faltando == null ? List.of() : List.copyOf(faltando);
        status = status == null ? Status.NOVA : status;
    }

    public static Vaga nova(String fonte, String titulo, String empresa, String cidade, String uf, String modelo,
            String url, String descricao, Instant publicadaEm) {
        return new Vaga(idPara(fonte, url), fonte, titulo, empresa, cidade, uf, modelo, url, descricao, publicadaEm,
                Instant.now(), List.of(), List.of(), null, List.of(), Status.NOVA);
    }

    /** Hash curto do URL sem query string nem fragmento: o mesmo anúncio vira o mesmo id. */
    public static String idPara(String fonte, String url) {
        String base = url;
        try {
            URI u = URI.create(url.trim());
            base = (u.getHost() == null ? "" : u.getHost().toLowerCase()) + u.getPath();
        } catch (IllegalArgumentException e) {
            int q = base.indexOf('?');
            if (q >= 0) {
                base = base.substring(0, q);
            }
        }
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest((fonte + "|" + base).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 8);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public Vaga comClassificacao(List<String> obrigatorias, List<String> desejaveis, Faixa faixa, List<String> faltando) {
        return new Vaga(id, fonte, titulo, empresa, cidade, uf, modelo, url, descricao, publicadaEm, coletadaEm,
                obrigatorias, desejaveis, faixa, faltando, status);
    }

    public Vaga comStatus(Status novo) {
        return new Vaga(id, fonte, titulo, empresa, cidade, uf, modelo, url, descricao, publicadaEm, coletadaEm,
                obrigatorias, desejaveis, faixa, faltando, novo);
    }
}

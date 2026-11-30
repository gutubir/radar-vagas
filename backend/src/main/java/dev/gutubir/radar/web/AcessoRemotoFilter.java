package dev.gutubir.radar.web;

import dev.gutubir.radar.Segredos;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Acesso de fora do computador (por um túnel como o do Cloudflare): o Radar tem dados pessoais (perfil, currículos),
 * então quem chega pelo túnel precisa da senha RADAR_SENHA do .env. Sem a senha configurada, o acesso de fora fica
 * fechado. No próprio computador (localhost, sem passar por túnel) nada muda.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AcessoRemotoFilter extends OncePerRequestFilter {

    private final Path env;

    public AcessoRemotoFilter(@Value("${radar.home:.}") String home) {
        this.env = Path.of(home, ".env");
    }

    /** O cloudflared e outros túneis/proxies acrescentam estes cabeçalhos; o navegador local não. */
    static boolean deFora(HttpServletRequest req) {
        return req.getHeader("Cf-Connecting-IP") != null || req.getHeader("X-Forwarded-For") != null
                || !"127.0.0.1".equals(req.getRemoteAddr()) && !"0:0:0:0:0:0:0:1".equals(req.getRemoteAddr());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws ServletException, IOException {
        if (!deFora(req)) {
            chain.doFilter(req, resp);
            return;
        }
        String senha = Segredos.ler(env, "RADAR_SENHA");
        if (senha == null || senha.isBlank()) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Acesso de fora desligado: falta RADAR_SENHA no .env");
            return;
        }
        if (!senhaCerta(req.getHeader("Authorization"), senha)) {
            resp.setHeader("WWW-Authenticate", "Basic realm=\"Radar de Vagas\", charset=\"UTF-8\"");
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        chain.doFilter(req, resp);
    }

    /** Basic com qualquer usuário e a senha do .env, comparada em tempo constante. */
    static boolean senhaCerta(String authorization, String senha) {
        if (authorization == null || !authorization.startsWith("Basic ")) {
            return false;
        }
        try {
            String par = new String(Base64.getDecoder().decode(authorization.substring(6).strip()),
                    StandardCharsets.UTF_8);
            String recebida = par.substring(par.indexOf(':') + 1);
            return MessageDigest.isEqual(recebida.getBytes(StandardCharsets.UTF_8),
                    senha.getBytes(StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}

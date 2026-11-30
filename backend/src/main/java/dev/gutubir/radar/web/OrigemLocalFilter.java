package dev.gutubir.radar.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Bloqueia pedidos que mudam algo (POST/PATCH...) vindos de páginas de outros sites, para um site qualquer
 * aberto no navegador não conseguir disparar coleta, preparo (que gasta IA) ou importação no Radar.
 */
@Component
public class OrigemLocalFilter extends OncePerRequestFilter {

    private static final Set<String> HOSTS = Set.of("localhost", "127.0.0.1", "[::1]", "::1");

    static boolean permitido(String origem) {
        return permitido(origem, null);
    }

    /** Local, ou a própria página do Radar aberta por outro endereço (o túnel, que já passou pela senha). */
    static boolean permitido(String origem, String hostDoPedido) {
        if (origem == null || origem.isBlank()) {
            return true;
        }
        try {
            URI uri = URI.create(origem.strip());
            String host = uri.getHost();
            if (host != null && hostDoPedido != null && uri.getAuthority().equalsIgnoreCase(hostDoPedido.strip())) {
                return true;
            }
            return host != null && HOSTS.contains(host.toLowerCase());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws ServletException, IOException {
        boolean leitura = "GET".equals(req.getMethod()) || "HEAD".equals(req.getMethod())
                || "OPTIONS".equals(req.getMethod());
        if (!leitura && !permitido(req.getHeader("Origin"), req.getHeader("Host"))) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Origem não permitida");
            return;
        }
        chain.doFilter(req, resp);
    }
}

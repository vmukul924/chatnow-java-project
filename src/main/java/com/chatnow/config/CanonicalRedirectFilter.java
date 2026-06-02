package com.chatnow.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Mirrors the canonical redirect middleware from server.js:
 *   - onrender.com → canonical domain (301)
 *   - http → https on canonical domain (301)
 */
@Component
public class CanonicalRedirectFilter implements Filter {

    @Value("${app.canonical.host}")
    private String canonicalHost;

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest  request  = (HttpServletRequest)  req;
        HttpServletResponse response = (HttpServletResponse) res;

        String host = request.getHeader("Host");
        if (host == null) host = "";
        host = host.toLowerCase();

        // onrender.com → canonical domain
        if (host.contains("onrender.com")) {
            response.setHeader("X-Robots-Tag", "noindex, nofollow");
            response.sendRedirect(301, "https://" + canonicalHost + request.getRequestURI());
            return;
        }

        // http → https on canonical domain
        String proto = request.getHeader("X-Forwarded-Proto");
        if (host.equals(canonicalHost) && proto != null && proto.equals("http")) {
            response.sendRedirect(301, "https://" + canonicalHost + request.getRequestURI());
            return;
        }

        chain.doFilter(req, res);
    }

    private void sendRedirect(HttpServletResponse response, int status, String url) throws IOException {
        response.setStatus(status);
        response.setHeader("Location", url);
    }
}

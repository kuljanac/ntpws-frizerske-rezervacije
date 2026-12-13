package hr.tvz.salon.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

/**
 * React reads the XSRF-TOKEN cookie and returns it in the X-XSRF-TOKEN header.
 * Loading the token on every request keeps the cookie present after login and logout.
 *
 * <p>Spring Security 6 zadano "maskira" CSRF token (XOR s nasumičnim bajtovima, zaštita od BREACH
 * napada), a React šalje neizmijenjenu vrijednost iz kolačića. Zato se vrijednost iz zaglavlja
 * {@code X-XSRF-TOKEN} provjerava izravno ({@code plain}), a maskirani oblik prihvaća se samo kad
 * zaglavlja nema ({@code xor}). Poziv {@code csrfToken.get()} u {@link #handle} učitava token pri
 * svakom zahtjevu, pa se kolačić {@code XSRF-TOKEN} postavlja i nakon prijave i nakon odjave.
 */
final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
    private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
    private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
        xor.handle(request, response, csrfToken);
        csrfToken.get();
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
        String header = request.getHeader(csrfToken.getHeaderName());
        return (StringUtils.hasText(header) ? plain : xor).resolveCsrfTokenValue(request, csrfToken);
    }
}
